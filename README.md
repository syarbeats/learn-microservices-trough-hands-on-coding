# Spring Boot Microservices Example

A small online shop split into microservices, showing the usual Spring Cloud building blocks working together:

| Concern | What this project uses | Where |
|---|---|---|
| API Gateway | **Spring Cloud Gateway** (reactive, `spring-cloud-starter-gateway-server-webflux`) | `api-gateway/`, routes in `config-repo/api-gateway.yml` |
| Config Server | **Spring Cloud Config Server**, composite backend | `config-server/` |
| Secret store | **HashiCorp Vault** (KV v2), served *through* the Config Server | `infra/vault/init.sh` |
| Service registry & discovery | **Netflix Eureka** | `discovery-server/` |
| Load balancing | **Spring Cloud LoadBalancer** (client side, round-robin) | `lb://` routes in the gateway, `@LoadBalanced RestClient` in order-service |
| Message broker | **RabbitMQ** via **Spring Cloud Stream** | `order.placed`, `stock.result`, `order.status`, `account.email` exchanges |
| E-mail | **Spring Mail** over SMTP, caught by **Mailpit** until you set a mail server | `notification-service/`, http://localhost:8025 |
| API docs | **springdoc-openapi** with **Swagger UI**, one page for all services | http://localhost:8080/swagger-ui.html |
| Web UI | **React** with TypeScript, built with **Vite**, served by nginx in Docker | `frontend/` |
| Domain services | product, inventory, order, notification, user | one Postgres database per service that stores data |

Versions: **Java 17+, Spring Boot 4.2.1, Spring Cloud 2026.0.1** (latest GA on Maven Central as of December 2026).

## Architecture

```mermaid
flowchart LR
    ui([React frontend :5173 / :3000]) -- /api --> gw
    client([Other clients]) --> gw[API Gateway :8080]

    subgraph platform[Platform]
        cfg[Config Server :8888]
        eur[Eureka :8761]
        vault[(Vault :8200)]
        repo[[config-repo/*.yml]]
    end

    gw -- lb:// --> prod1[product-service #1]
    gw -- lb:// --> prod2[product-service #2]
    gw -- lb:// --> inv[inventory-service :8083]
    gw -- lb:// --> ord[order-service :8082]
    gw -- lb:// --> notif[notification-service :8084]
    gw -- lb:// --> usr[user-service :8085]

    ord -- "REST, @LoadBalanced" --> prod1
    ord -- "REST, @LoadBalanced" --> prod2

    ord -- order.placed --> mq{{RabbitMQ}}
    mq -- order.placed --> inv
    inv -- stock.result --> mq
    mq -- stock.result --> ord
    ord -- order.status --> mq
    mq -- order.status --> notif
    usr -- account.email --> mq
    mq -- account.email --> notif
    notif -- SMTP --> mail[(Mailpit :8025, or your mail server)]

    cfg --- vault
    cfg --- repo
```

Every service starts by asking the **Config Server** for its configuration. The Config Server merges two sources:

1. **Vault** (`secret/application` for everyone, `secret/<service-name>` per service) for DB passwords, broker credentials and API keys.
2. **`config-repo/`** files (`application.yml` for everyone, `<service-name>.yml` per service) for everything else.

Services then register in **Eureka** and find each other by name (`product-service`, `order-service`, ...), never by host and port.

### The order flow (choreography saga)

1. `POST /api/orders` reaches **order-service** through the gateway.
2. order-service looks up each product's name and price in **product-service** with a load-balanced `RestClient` (`http://product-service/...`), saves the order as `PENDING` and publishes **`order.placed`**. It answers `202 Accepted`.
3. **inventory-service** consumes `order.placed`, reserves all lines or none, and publishes **`stock.result`**.
4. order-service consumes `stock.result`, marks the order `CONFIRMED` or `REJECTED`, and publishes **`order.status`**.
5. **notification-service** consumes `order.status` and e-mails the customer. It also keeps the last 50 e-mails at `GET /api/notifications`.

### User accounts

**user-service** owns the accounts of the shop: email, name, role (`CUSTOMER` or `ADMIN`) and status (`ACTIVE` or `DEACTIVATED`). It keeps three rules:

- An email address belongs to one account, whatever its case. A duplicate is answered with `409 Conflict`.
- Accounts are deactivated, not deleted, and can be activated again.
- The only active admin can't be deactivated or made a customer (`409 Conflict`).

### Signing in

Visitors can browse the catalog. To order they need an account, and there are two ways in:

- **Email and password.** `POST /api/sign-up` creates a customer in user-service, which stores only a PBKDF2 hash of the password. The customer confirms their email address with a link, and can then log in. `POST /api/login` is handled by the gateway: it asks user-service to check the password and then opens a session.
- **Google** (OAuth 2.0 / OpenID Connect). The gateway sends the visitor to Google, and user-service finds or creates their account. It needs `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in `.env`; without them, only email and password work.

Either way the gateway keeps the session (cookie `SESSION`) and tells the services who is calling in the headers `X-User-Email` and `X-User-Role`. It removes those headers from incoming requests. The services check the admin role again and log who changed what (search the logs for `Audit:`). Customers see their own orders; stock, users, messages and adding products are for admins. Every change needs the CSRF token: send the value of the `XSRF-TOKEN` cookie back in the `X-XSRF-TOKEN` header.

Two kinds of e-mail contain a link that proves who can read the mail of an address:

| E-mail | Asked for with | The link opens | It works for |
|---|---|---|---|
| Confirm your address | `POST /api/sign-up`, `POST /api/verify-email/resend` | `/verify-email`, which calls `POST /api/verify-email` | 24 hours |
| Choose a new password | `POST /api/forgot-password` | `/reset-password`, which calls `POST /api/reset-password` | 1 hour |

user-service creates the link's token and publishes **`account.email`**, and notification-service writes and sends the e-mail. The rules:

- A link works once, and a newer one replaces it. The database only has a hash of the token.
- An account gets at most one e-mail of each kind per minute.
- Asking for a link is answered the same whether or not the account exists.
- A new password ends the sessions that were opened with the old one, and confirms the address too.
- If an admin changes the email address of an account, the new one has to be confirmed before the next login with a password.
- Signing up with the email of an existing account is refused (`409 Conflict`). It never adds a password to that account. Its owner can choose one with "Forgot your password?", also when an admin created the account.
- The first Google sign-in to an account removes its password, in case someone else signed up with the address. Its owner can choose a new one in the same way, and use both. Signing in with Google ends the account's password sessions.

Accounts that signed up before addresses were verified have to confirm theirs at the next login.

Nobody can sign up as an admin. An admin gives the role to others on the Users page. The first one has to be set in the database, after signing up:

```bash
docker compose exec postgres psql -U postgres -d userdb -c "UPDATE users SET role = 'ADMIN' WHERE email = 'you@example.com'"
```

The role is read at sign-in, so log out and in again afterwards.

### Sending real e-mail

Out of the box every e-mail ends up in **Mailpit**, a test inbox at **http://localhost:8025**, and nothing leaves your computer. To deliver e-mail for real, put the SMTP details of a mail provider in `.env`:

```ini
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=you@gmail.com
MAIL_PASSWORD="your app password"
MAIL_FROM="Deskside <you@gmail.com>"
```

Then write them to Vault and restart notification-service:

```powershell
docker compose up vault-init
.\scripts\run-all.ps1          # Option B: docker compose -f docker-compose.yml -f docker-compose.apps.yml restart notification-service
```

- **Gmail** needs an [app password](https://myaccount.google.com/apppasswords), not your normal one. You can only create one with 2-Step Verification switched on. Gmail is fine for trying this out; for a real shop use a provider for transactional e-mail and your own domain.
- The connection is always encrypted: TLS on port 465, STARTTLS on every other port.
- `SHOP_URL` is the address in the links. The defaults only work on this computer: `http://localhost:5173` with `run-all`, `http://localhost:3000` in Docker. With `run-all`, set it as an environment variable, because the services don't read `.env`.
- The sample users and the smoke test have `@example.com` addresses, which can't receive e-mail. Don't order as them with a real mail server, because bounces harm your reputation as a sender.
- If the mail server can't be reached, notification-service tries again for a while. After that, account e-mails wait in the queue `account.email.notification-service.dlq` for a day, and order e-mails are dropped.

To go back to Mailpit, empty `MAIL_HOST` and do the same again.

## Services and ports

| Service | Port | Notes |
|---|---|---|
| frontend | 5173 (dev server) / 3000 (Docker) | the web shop; forwards `/api` to the gateway |
| api-gateway | 8080 | the only backend port clients need |
| config-server | 8888 | `GET /{service}/default` with header `X-Config-Token: root` |
| discovery-server (Eureka) | 8761 | dashboard at http://localhost:8761 |
| product-service | 8081 (+ 8091 for a 2nd instance) | `/products`, `/products/{id}`, `/products/config-info` |
| order-service | 8082 | `/orders`, `/orders/{id}` |
| inventory-service | 8083 | `/inventory`, `/inventory/{productId}` (`PUT ?quantity=`) |
| notification-service | 8084 | `/notifications`, sends the e-mails |
| user-service | 8085 | `/sign-up`, `/verify-email`, `/forgot-password`, `/users`, `/users/{id}`, `/users/{id}/activate`, `/users/{id}/deactivate` |
| Vault | 8200 | UI at http://localhost:8200, token `root` |
| RabbitMQ | 5672 / 15672 | UI at http://localhost:15672, `shop` / `rabbit-pw-change-me` |
| Mailpit | 1025 (SMTP) / 8025 | test inbox at http://localhost:8025, only reachable from this computer |
| PostgreSQL | 5432 | databases `productdb`, `inventorydb`, `orderdb`, `userdb` |

## Code layout

The domain services share one package layout. A request goes from controller to service to repository, and controllers never use a repository directly.

| Package | What is in it |
|---|---|
| `controller` | REST endpoints: validation, status codes, API docs |
| `service` | business rules and transactions |
| `repository` | Spring Data JPA repositories |
| `model` | entities and their enums |
| `dto` | request bodies |
| `messaging`, `events` | broker listeners, and the messages they exchange |
| `client` | calls to other services (order-service) |
| `config`, `filter` | API docs setup, seed data, HTTP filters |

A service only has the packages it needs. notification-service keeps its e-mails in memory, for example, so it has no `repository`. The `*Application` class stays in the root package, because Spring scans for components from there down.

## Running it

Prerequisites: **JDK 17+**, **Docker Desktop** (also used by the tests), Maven 3.9+ (or IntelliJ's bundled Maven), and **Node.js 22.22+** for the frontend.

> The Maven wrapper (`mvnw` / `mvnw.cmd`) downloads Maven 3.9.11 on first use. If `.mvn/wrapper/` is missing, recreate it with `mvn -N wrapper:wrapper -Dmaven=3.9.11`, or use `mvn` directly.

### Option A: infrastructure in Docker, services on your machine (best for development)

**One command:** starts the infrastructure, then each jar in dependency order (Config Server, Eureka, the domain services with two product-service instances, then the gateway) and the frontend dev server, waiting for each to report healthy. It builds the jars first if they are missing. Logs go to `logs\<service>.log`. Then open **http://localhost:5173**.

```powershell
.\scripts\run-all.ps1            # Windows (add -Build to rebuild, -NoInfra, -NoFrontend, -SingleProduct)
.\scripts\run-all.ps1 -Stop      # stop all services (infrastructure keeps running: docker compose down)
bash scripts/run-all.sh           # macOS / Linux / Git Bash (--build, --no-infra, --no-frontend, --single-product, --stop)
```

If PowerShell blocks the script, run `powershell -ExecutionPolicy Bypass -File .\scripts\run-all.ps1`.

**Step by step**, if you prefer separate terminals:

```powershell
# 1. Infrastructure: Vault (+ secrets), Postgres, RabbitMQ, Mailpit
docker compose up -d

# 2. Build all services
.\mvnw.cmd package -DskipTests          # macOS/Linux: ./mvnw package -DskipTests

# 3. Start the platform first, each in its own terminal, from this folder
java -jar config-server\target\config-server.jar
java -jar discovery-server\target\discovery-server.jar

# 4. Then the rest (any order)
java -jar api-gateway\target\api-gateway.jar
java -jar product-service\target\product-service.jar
java -jar product-service\target\product-service.jar --server.port=8091   # 2nd instance
java -jar inventory-service\target\inventory-service.jar
java -jar order-service\target\order-service.jar
java -jar notification-service\target\notification-service.jar
java -jar user-service\target\user-service.jar

# 5. The frontend, on http://localhost:5173
cd frontend
npm ci
npm run dev
```

You can also run each `*Application` class from IntelliJ. Start config-server with the project root as working directory so it finds `config-repo/`.

### Option B: everything in Docker

```powershell
.\mvnw.cmd package -DskipTests
docker compose -f docker-compose.yml -f docker-compose.apps.yml up -d --build
```

The shop is then at **http://localhost:3000**. This starts two product-service replicas. Only ports 3000, 8080, 8761 and 8888 (plus the infrastructure UIs) are published. Don't run Option A at the same time, because the ports clash.

Stop with `docker compose -f docker-compose.yml -f docker-compose.apps.yml down` (add `-v` to wipe the databases).

## The frontend

`frontend/` is a single-page app that uses every route of the gateway:

| Page | What it does | API |
|---|---|---|
| Log in, Sign up | email and password, or Google | `POST /api/login`, `POST /api/sign-up` |
| Verify email, Forgot password, Reset password | the pages behind the e-mailed links | `POST /api/verify-email`, `/api/forgot-password`, `/api/reset-password` |
| Shop | catalog with stock levels, add to cart | `GET /api/products`, `GET /api/inventory` |
| Cart | change quantities, place the order | `POST /api/orders` |
| Order | follows the order saga live: polls while the order is `PENDING` | `GET /api/orders/{id}` |
| Orders | your orders, or all of them for an admin, newest first | `GET /api/orders` |
| Stock | set stock levels, add products | `PUT /api/inventory/{id}`, `POST /api/products` |
| Users | list and add users, change their details and role, deactivate them | `/api/users` |
| Messages | the last e-mails, without the links that open an account | `GET /api/notifications` |

To see a rejected order, put 5 headsets in the cart: only 2 are in stock. The cart warns about it but still lets you order, because inventory-service makes the decision.

The browser only talks to the origin that served the page, so the gateway needs no CORS configuration: the Vite dev server (`vite.config.ts`) and nginx (`nginx.conf.template`) both forward `/api`, `/oauth2`, `/login/oauth2` and `/logout` to the gateway. Set `GATEWAY_URL` to point either of them somewhere else.

```bash
cd frontend
npm run dev      # dev server with hot reload
npm test         # component tests against a fake gateway (Vitest, Testing Library, MSW)
npm run lint
npm run build    # type check and production build into dist/
```

## API docs (Swagger UI)

Open **http://localhost:8080/swagger-ui.html** and pick a service in the top right corner. "Try it out" sends the requests through the gateway, so they take the same path as those of any other client.

| | Swagger UI | OpenAPI document |
|---|---|---|
| All services, through the gateway | http://localhost:8080/swagger-ui.html | `http://localhost:8080/api-docs/<service>` |
| One service directly (Option A only) | `http://localhost:<port>/swagger-ui.html` | `http://localhost:<port>/v3/api-docs` |

Each domain service generates its own document from its controllers with springdoc-openapi. The gateway only routes to those documents and lists them in its UI (both in `config-repo/api-gateway.yml`). When it fetches one, it adds the header `X-Api-Prefix: /api`, and the service's `OpenApiConfig` uses that as the server URL.

For a new service, add the springdoc dependency and an `OpenApiConfig`, then a docs route and a `springdoc.swagger-ui.urls` entry in `config-repo/api-gateway.yml`.

## Try it with curl

Give it ~30 seconds after start-up so every service has registered in Eureka. On Windows PowerShell use `curl.exe` (plain `curl` is an alias for `Invoke-WebRequest`); for the JSON bodies, Git Bash or WSL is easier.

```bash
# Catalog through the gateway
curl http://localhost:8080/api/products

# Load balancing: run this a few times and watch X-Served-By alternate between instances
curl -i http://localhost:8080/api/products/1

# Config + secrets: greeting from config-repo, DB user and a shared secret from Vault
curl http://localhost:8080/api/products/config-info

# Sign up and log in. cookies.txt keeps the session and the CSRF token, which every change needs
curl -c cookies.txt http://localhost:8080/api/products
token() { awk '$6 == "XSRF-TOKEN" { print $7 }' cookies.txt; }
curl -b cookies.txt -H "X-XSRF-TOKEN: $(token)" http://localhost:8080/api/sign-up \
     -H "Content-Type: application/json" \
     -d '{"email":"cara@example.com","fullName":"Cara Lim","password":"correct horse battery"}'

# Open the link in the e-mail at http://localhost:8025, press Confirm, and then log in
curl -b cookies.txt -c cookies.txt -H "X-XSRF-TOKEN: $(token)" http://localhost:8080/api/login \
     --data-urlencode "username=cara@example.com" --data-urlencode "password=correct horse battery"
curl -b cookies.txt http://localhost:8080/api/me

# Place an order (confirmed)
curl -b cookies.txt -H "X-XSRF-TOKEN: $(token)" http://localhost:8080/api/orders \
     -H "Content-Type: application/json" \
     -d '{"items":[{"productId":1,"quantity":2},{"productId":2,"quantity":1}]}'

# Place an order that fails: product 4 only has 2 units in stock
curl -b cookies.txt -H "X-XSRF-TOKEN: $(token)" http://localhost:8080/api/orders \
     -H "Content-Type: application/json" -d '{"items":[{"productId":4,"quantity":5}]}'

# A moment later: statuses and stock
curl -b cookies.txt http://localhost:8080/api/orders
curl http://localhost:8080/api/inventory
```

**Change config without restarting:** edit `demo.greeting` in `config-repo/application.yml`, then
`curl -X POST http://localhost:8081/actuator/refresh` and call `/api/products/config-info` again
(`ConfigInfoController` is `@RefreshScope`). In Option B the config files are baked into the image, so rebuild it instead.

**See the secrets:** open the Vault UI (token `root`), Secrets, `secret/`. Or ask the Config Server directly:
`curl -H "X-Config-Token: root" http://localhost:8888/order-service/default`.

**Watch messages:** RabbitMQ UI, Exchanges and Queues (`order.placed.inventory-service`, `stock.result.order-service`, `order.status.notification-service`, `account.email.notification-service`).

**Kill an instance:** stop one product-service. Eureka drops it within about 10 seconds and the load balancer stops sending it traffic. The gateway also retries failed GETs.

## Tests

```powershell
mvn verify            # all backend tests; Docker Desktop must be running (Testcontainers)
mvn test -pl order-service      # one service
```

| Service | Unit tests | Integration tests |
|---|---|---|
| product-service | | full app + real Postgres (Testcontainers): seed data, 404, validation, `X-Served-By`, config/secret wiring |
| inventory-service | `StockService`: all-or-nothing reservation | `order.placed` in, `stock.result` out, stock decremented in Postgres |
| order-service | `CustomerOrder` totals and status, `OrderService` saga steps, `ProductClient` HTTP contract | REST in, `order.placed` out, `stock.result` in, `order.status` out, CONFIRMED / REJECTED in Postgres |
| notification-service | | `order.status` and `account.email` in, mail handed to the mail server and visible at `/notifications`, links hidden there |
| user-service | `UserService`: duplicate email, last active admin, who gets which e-mail | full app + real Postgres: create, change, deactivate, validation, conflicts, two admins deactivated at the same time, sign-up, password check, first Google sign-in; e-mailed links that are used twice, replaced, expired or used at the same time |
| api-gateway | | real routes from `config-repo/api-gateway.yml` against a fake backend: prefix stripping, correlation id, 404, Swagger UI and docs routes; who may call what; password login with real sessions, ended by a password reset |
| config-server | | serves the real `config-repo/` files (catches YAML mistakes) |
| discovery-server | | starts and reports healthy |
| frontend (`npm test`) | cart logic, API error messages | pages against a fake gateway: catalog, checkout, order status, stock, users, login and sign-up, e-mailed links |

How the tests stay independent of the platform:

- They run under the Spring profile **`test`**. The `configserver:` import in each service's `application.yml` is switched off for that profile, and `src/test/resources/application-test.yml` imports the real `config-repo/` files directly and turns Eureka off. Secrets that would come from Vault are given dummy values there.
- **Postgres** is a throwaway container per test class (`@ServiceConnection` with Testcontainers 2).
- **RabbitMQ** is replaced by the Spring Cloud Stream **test binder** (`@EnableTestBinder`), so messages go through the real bindings and JSON conversion without a broker.
- The gateway test swaps Eureka for the **simple discovery client** pointing at an in-process fake service.

### End-to-end smoke test

`scripts/smoke-test.sh` drives the running stack through the gateway: API docs, catalog, config and Vault secret, load balancing, sign-up, e-mail verification, login, password reset, a confirmed order, and a rejected order. It reads the links from Mailpit and adds a customer on every run. With a real mail server, run it with `MAILPIT=` (empty): it then stops before sign-up. It needs only bash and curl (Git Bash works on Windows).

```bash
docker compose -f docker-compose.yml -f docker-compose.apps.yml up -d --build
EXPECT_INSTANCES=2 FRONTEND=http://localhost:3000 bash scripts/smoke-test.sh
```

## CI/CD

The pipeline is a GitHub Actions workflow in **`.github/workflows/ci.yml`**.

| Stage | Runs on | What it does |
|---|---|---|
| **build** | every push and PR | `mvn verify`: all unit and integration tests. Uploads test reports and the jars. |
| **frontend** | every push and PR, next to build | Lints, tests and builds the React app. |
| **smoke-test** | after build and frontend | Starts the whole stack with Docker Compose (two product-service replicas) and runs `scripts/smoke-test.sh`. Dumps all logs on failure. |
| **publish** | pushes to `main` and `v*` tags | Builds one image per service and one for the frontend, and pushes them to GitHub Container Registry as `ghcr.io/<owner>/shop-<service>`, tagged `sha-<commit>`, plus `latest` on main and `1.2.3` for tag `v1.2.3`. Uses the built-in `GITHUB_TOKEN`, so no setup is needed. |
| **deploy** | `main`, only when `DEPLOY_HOST` is set | Copies the compose files to a Docker host over SSH, pulls the new images with `docker-compose.deploy.yml`, restarts, then runs the smoke test against that host, up to the part that needs a login. |

To switch on **deploy**, in the GitHub repository go to Settings, then Secrets and variables, then Actions, and add:

- Variable `DEPLOY_HOST` (the server's hostname or IP). Optional: `DEPLOY_USER` (default `deploy`) and `DEPLOY_DIR` (default `shop`).
- Secret `DEPLOY_SSH_KEY`: a private key whose public half is in that user's `authorized_keys`. The server needs Docker with the compose plugin, and `docker login ghcr.io` if the images are private.
- Optional: add required reviewers to the `production` environment (Settings, then Environments) for a manual approval before each deployment.

The deploy job targets the simplest useful setup, a single Docker host. For Kubernetes, keep build/smoke-test/publish and replace the deploy job with `kubectl apply` or Helm, and you would normally drop Eureka in favour of Kubernetes Services.

## Choices and assumptions

The main design decisions, and the alternatives:

- **Eureka** for discovery rather than Consul or Kubernetes services. It is the classic Spring Cloud option and needs no extra infrastructure. On Kubernetes you would normally drop Eureka and the client-side load balancer and use K8s Services instead.
- **Vault behind the Config Server** (composite backend) instead of each service talking to Vault with `spring-cloud-starter-vault-config`. Services need only one dependency and one URL, and secrets are still never written in files. Each service sends a Vault token (`spring.cloud.config.token`, env `VAULT_TOKEN`) which the Config Server forwards to Vault. The direct-to-Vault approach is the better choice if you need dynamic database credentials or per-service policies.
- **Vault in dev mode** (in-memory, root token `root`). Restarting the Vault container wipes the secrets: run `docker compose up vault-init` to write them again. [OpenBao](https://openbao.org) is a drop-in open-source fork if Vault's BSL licence is a concern.
- **RabbitMQ** rather than Kafka: lighter to run locally and a natural fit for commands/events between a few services. The code uses **Spring Cloud Stream**, so switching to Kafka is a dependency change (`spring-cloud-stream-binder-kafka`) plus broker settings, not a code change.
- **Native (file) config backend** pointing at `config-repo/`. In real use, set `type: git` with a `uri` so config is versioned and reviewed separately.
- **PostgreSQL, one database per service**, schema created by Hibernate `ddl-auto: update`. Use Flyway or Liquibase for real schemas.
- **Each service owns its copy of the event records** (no shared "common" library), so services can be released independently.
- **Demo credentials** are defaults in `docker-compose.yml` (override them by copying `env.example` to `.env`). They only configure the containers and seed Vault; the services never read them directly.

### Simplifications you'd fix in production

- Swagger UI is open to everyone: switch it off with `springdoc.swagger-ui.enabled: false` and `springdoc.api-docs.enabled: false`, or put it behind a login.
- No limit on login attempts, sign-ups or requests for e-mail, apart from one e-mail per account per minute: add one per account and per IP address, for example with the gateway's `RequestRateLimiter` (needs Redis).
- Sessions live in the gateway's memory, so a restart signs everyone out and there can only be one gateway: add Spring Session with Redis. A deactivated or changed account keeps its old rights until its session ends.
- The services check the role in the user headers, but trust the headers themselves, so only the gateway may reach them: don't publish their ports.
- Everything runs over plain HTTP: put TLS in front of the frontend and the gateway, and mark the session cookie `Secure`.
- No transactional outbox: if RabbitMQ is down when an order is saved, the `order.placed` event is lost. An e-mail that is requested before notification-service has ever run is lost too, because its queue doesn't exist yet; ask for another one.
- No circuit breaker on order to product calls: add Spring Cloud CircuitBreaker (Resilience4j).
- No distributed tracing: add Micrometer Tracing + Zipkin/Tempo. The gateway already adds an `X-Correlation-Id` header.
- Single Eureka and single Config Server: run two or more of each.

## Security scan

The project is checked with [owasp-top10-scanner-tool](https://github.com/syarbeats/owasp-top10-scanner-tool). From the root of this repository:

```bash
node /path/to/owasp-top10-scanner-tool/index.js scan . \
  --config security/owasp-scanner.json --baseline security/owasp-baseline.json
```

`security/owasp-scanner.json` leaves out the test files. `security/owasp-baseline.json` holds the findings that were reviewed and accepted: the scanner compares text patterns, so it reports every call named `add`, `update` or `save`, also when access is checked and the change is logged. New findings are still reported. After reviewing them, add `--update-baseline` to accept what is left.

## Troubleshooting

- **Services fail with "Could not locate PropertySource"**: the Config Server isn't up yet, or Vault has no secrets (run `docker compose up vault-init`).
- **Gateway returns 503**: the target service hasn't registered in Eureka yet. Wait ~30 seconds or check http://localhost:8761.
- **Windows: calls between services time out** although each service works on its own port: with `prefer-ip-address: true` a service may register a virtual adapter IP (Hyper-V, WSL, VPN). Check the IPs in the Eureka dashboard. Fix it by adding, for example,
  `spring.cloud.inetutils.preferred-networks: 192.168` to `config-repo/application.yml`, or by setting `eureka.instance.prefer-ip-address: false`.
- **No e-mail arrives**: look in Mailpit (http://localhost:8025) if `MAIL_HOST` is empty. Otherwise check the spam folder and `logs/notification-service.log`, which has the mail server's answer.
- **A service fails with `database "..." does not exist`**: the one-shot `postgres-init` container creates missing databases on every `docker compose up -d`. Run that again and check `docker compose logs postgres-init`.

## Project layout

```
.
├── pom.xml                    parent POM (Boot + Spring Cloud BOM)
├── docker-compose.yml         Vault, vault-init, Postgres, postgres-init, RabbitMQ, Mailpit
├── docker-compose.apps.yml    all Spring Boot services and the frontend in Docker
├── docker-compose.deploy.yml  servers: use images from the registry instead of building
├── .github/workflows/ci.yml   CI/CD pipeline
├── scripts/run-all.ps1|.sh    start/stop everything in dependency order
├── scripts/smoke-test.sh      end-to-end check through the gateway
├── Dockerfile                 one image recipe for every Java module (--build-arg MODULE=...)
├── env.example                optional overrides for the demo credentials (copy to .env)
├── config-repo/               configuration served by the Config Server
├── infra/vault/init.sh        writes secrets into Vault
├── infra/postgres/            creates one database + user per service
├── frontend/                  React web UI (own Dockerfile and nginx config)
├── config-server/
├── discovery-server/
├── api-gateway/
├── product-service/
├── inventory-service/
├── order-service/
├── notification-service/
└── user-service/
```
