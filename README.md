# Strategy Algorithmic Trading

Multi-user, multi-broker, event-driven algorithmic trading platform for cryptocurrency (**Bybit V5**) and equity/ETF (**Interactive Brokers**) markets.

Users compose custom trading strategies in a no-code **Strategy Builder** (combining technical indicators into disjunctive normal form `AND`/`OR` condition groups) and selectively share proprietary strategies with other users without exposing underlying indicator parameters.

### Supported Brokers
- **Bybit V5** — implemented (public WebSocket market data, REST historical kline backfill, private order execution, and exchange-native trailing stop-loss management).
- **Interactive Brokers (IBKR)** — planned (broker-agnostic ports, `BrokerCode.IBKR`, and domain contracts are in place; execution and market feed adapters are not implemented yet).

---

## Key Features

- **Low-Latency Execution on Java 25 Virtual Threads:** Dedicated Virtual Thread per active bot instance with `ReentrantLock` synchronization (zero `synchronized` blocks on hot paths to prevent carrier-thread pinning).
- **Modular Technical Analysis Engine (`ta4j-core`):** 13 stateless indicator evaluators (`SMA_CROSS`, `MACD`, `CMF`, `SAR`, `AO`, `ULTOSC`, `CCI`, `ROC`, `KAMA`, `STOCH`, `STOCH_RVI` including custom Ehlers Stochastic RVI, plus the non-directional trend/flat filters `ADX` and `CHOP`) evaluated into `java.util.BitSet` direction masks.
- **Flexible Exit & Risk Management:** Supports signal-based market exits, exchange-native atomic Trailing Stop-Loss updates on candle close (e.g., Parabolic SAR), hybrid exits, and risk-percentage position sizing.
- **Proprietary Strategy Sharing (RBAC):** Fine-grained access control allowing authors to share live executable strategies while keeping indicator formulas private (`allow_copy` flag).
- **Strict Microservice Table Ownership:** Each PostgreSQL table has a single owning service; cross-service reads use internal REST contracts (`@HttpExchange` + `RestClient`) secured via constant-time `X-Internal-Token` authentication.

---

## Architecture

| Module | Port | Responsibility | Owned Tables |
| :--- | :---: | :--- | :--- |
| **`common-contracts`** | — | Shared DTO records, wire enums, Kafka events, common Spring properties | — |
| **`portal-api`** | `8080` | Flyway schema owner, Thymeleaf + HTMX UI, Spring Security RBAC, Strategy Builder & sharing | `users`, `broker*`, `instrument*`, `indicator*`, `strategy*`, `algotrading` |
| **`market-collector`** | `8081` | Exchange WebSocket/REST market data ingestion, candle aggregation, Kafka producers | `candle` |
| **`trading-engine`** | `8082` | Virtual Thread workers, `ta4j-core` indicators, `BitSet` DNF evaluator, broker adapters | `orders`, `position`, `signal` |

---

## Tech Stack

- **Core & Concurrency:** Java 25 LTS (Project Loom Virtual Threads), Maven Multi-Module
- **Backend & Web:** Spring Boot 4.2, Spring Web (`@HttpExchange` / `RestClient`), Spring Data JPA, Spring Security, Spring Validation, Spring Actuator
- **UI:** Thymeleaf, HTMX, Spring Security Extras
- **Messaging & Data:** Apache Kafka (KRaft mode), PostgreSQL 16 (`JSONB`, `NUMERIC(20, 8)`), Flyway
- **Quant & Mapping:** `ta4j-core`, `java.util.BitSet`, `BigDecimal`, MapStruct, Lombok
- **Testing:** JUnit 5, AssertJ, Mockito, Instancio, MockMvc, WireMock, Testcontainers (PostgreSQL)
- **Infrastructure & CI/CD:** Docker Compose, GitHub Actions (`ghcr.io`), Kubernetes (`k3s` / Helm)
- **Observability:** Grafana, Loki, Alloy

---

## Engineering Conventions

- **Persistence & Mapping:** Anemic JPA entities validated via `hibernate.ddl-auto=validate` against Flyway migrations; all Entity-to-DTO mappings generated at compile time via MapStruct (`unmappedTargetPolicy = ERROR`).
- **Monetary Precision:** Strict `BigDecimal` (`NUMERIC(20, 8)`) for prices, volumes, PnL, and fees; primitive `double` isolated inside `ta4j-core` math calculations.

---

## Docker Deployment

### CI/CD Pipeline
The workflow in `.github/workflows/deploy.yml` separates continuous integration from selective deployment:

- **Pull Requests & `push` to `main`:** runs the full Maven reactor test suite (`mvn test`) on Java 25 without rebuilding images or touching the production host.
- **Selective Release via Git Tags:** pushing a module tag builds and publishes only the targeted service image to **GHCR** (`ghcr.io`, tagged with `$GITHUB_SHA` and `latest`) and deploys it on the VPS via a **GitHub Actions Self-Hosted Runner** (`docker compose up -d --no-deps`):
  - `portal-api/vX.Y.Z` — builds and redeploys `portal-api`
  - `market-collector/vX.Y.Z` — builds and redeploys `market-collector`
  - `trading-engine/vX.Y.Z` — builds and redeploys `trading-engine`
  - `trading-platform-parent/vX.Y.Z` (or manual `workflow_dispatch`) — builds and redeploys all three application services

## Installation

Prerequisites: Docker Engine with the Compose v2 plugin, Git, and GHCR pull access if the container packages are private.

1. Clone the repository and create the external network:

   ```shell
   git clone https://github.com/VasilyevR/StrategyAlgoTrading.git
   cd StrategyAlgoTrading
   docker network create trading-net
   ```

2. Create and configure the environment file. Set every placeholder secret; override `IMAGE_NAMESPACE` and `IMAGE_TAG` when needed:

   ```shell
   cp deploy/docker-compose/.env.example deploy/docker-compose/.env
   ```

3. Start infrastructure and edge first, wait until PostgreSQL and Kafka report healthy, then start the application services:

   ```shell
   docker compose --env-file deploy/docker-compose/.env -f deploy/docker-compose/docker-compose.infra.yml up -d
   docker compose --env-file deploy/docker-compose/.env -f deploy/docker-compose/docker-compose.infra.yml ps
   docker compose --env-file deploy/docker-compose/.env -f deploy/docker-compose/docker-compose.app.yml up -d
   ```

4. Verify service status and actuator readiness:

   ```shell
   docker compose --env-file deploy/docker-compose/.env -f deploy/docker-compose/docker-compose.app.yml ps
   curl --fail http://localhost:8080/actuator/health/readiness
   curl --fail http://localhost:8081/actuator/health/readiness
   curl --fail http://localhost:8082/actuator/health/readiness
   ```

The portal API is published on host port `8080` by default. Set `PORTAL_API_PORT` in `deploy/docker-compose/.env` to use a different host port, and use that port when checking portal readiness.

### Fix Kafka Data Directory Permissions (if Kafka restarts in a loop)

If the mounted Kafka data volume is owned by `root`, Kafka will fail on `/var/lib/kafka/data/meta.properties` and enter a restart loop.
Fix ownership on the Kafka data volume (/var/lib/kafka/data) before starting the infrastructure stack.

---

## Kubernetes Deployment (Optional)

Docker Compose remains the primary production deployment method, while `deploy/helm/trading-platform/` provides an optional Helm chart for Kubernetes clusters (including local testing with `kind`).

### Local Cluster Setup (`kind` + Helm)

Prerequisites: `kubectl`, `kind`, and `helm` (`v3+`).

1. Create a local `kind` cluster with port `8080` mapped to the `portal-api` NodePort (`30080`):

   ```shell
    ./deploy/helm/install.sh
   ```

2. Install or upgrade the Helm release using values-local.yaml and explicit runtime secrets:

   ```shell
    helm upgrade --install trading deploy/helm/trading-platform \
      --namespace trading --create-namespace \
      -f deploy/helm/trading-platform/values-local.yaml \
      --set secrets.postgresPassword=localpass \
      --set secrets.internalServiceToken=local-internal-token \
      --set secrets.cryptoMasterKey="$(openssl rand -base64 32)" \
      --set secrets.portalAdminPassword=here-your-password
   ```

3. Wait until all pods reach 1/1 Running and verify portal readiness at http://localhost:8080:

   ```shell
    kubectl -n trading get pods -w
    curl -fsS http://localhost:8080/actuator/health/readiness
   ```

Single-Instance Stateful Workers: market-collector and trading-engine run with replicas: 1 and strategy.type: Recreate to prevent duplicate market subscriptions or concurrent order execution during rollouts.

5. Optional: Start Observability Stack (Grafana + Loki + Alloy)

Set `GRAFANA_PORT`, `GRAFANA_ADMIN_USER`, and `GRAFANA_ADMIN_PASSWORD` in `deploy/docker-compose/.env`, restrict port `3000` in your firewall to a trusted IP/VPN, and start the stack:

```shell
# Restrict Grafana access to a trusted IP or VPN subnet
sudo ufw allow from <TRUSTED_IP_OR_SUBNET> to any port 3000 proto tcp
sudo ufw reload

# Start Loki, Grafana Alloy, and Grafana
docker compose -p trading-observability \
  --env-file deploy/docker-compose/.env \
  -f deploy/docker-compose/docker-compose.observability.yml \
  up -d

# Verify containers are running
docker compose -p trading-observability \
  --env-file deploy/docker-compose/.env \
  -f deploy/docker-compose/docker-compose.observability.yml \
  ps
```

Keep `deploy/docker-compose/.env` on the VPS and outside version control. The GitHub Actions workflow publishes the service images to GHCR and deploys commit-tagged images on `main`; the self-hosted runner needs Docker Compose, access to `trading-net`, and GHCR pull credentials.