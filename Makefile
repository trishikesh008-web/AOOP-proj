# One-command startup for the SlotSnap stack.
#
#   make up      build images, start PostgreSQL + MailHog + API, wait for health
#   make smoke   run the end-to-end smoke test against the running API
#   make down    stop everything (add `make clean` to also delete the database volume)

SHELL := /bin/bash
COMPOSE ?= docker compose
MVN ?= mvn
API_URL ?= http://127.0.0.1:8080
HEALTH_TIMEOUT_SECONDS ?= 240

.DEFAULT_GOAL := help
.PHONY: help up down restart wait logs ps smoke test integration verify fmt clean

help: ## Show this list of commands
	@awk 'BEGIN {FS = ":.*## "; printf "SlotSnap commands:\n\n"} \
		/^[a-zA-Z_-]+:.*## / {printf "  make %-12s %s\n", $$1, $$2}' $(MAKEFILE_LIST)

up: ## Build images and start the full stack, then wait for the API
	$(COMPOSE) up -d --build
	@$(MAKE) --no-print-directory wait

wait: ## Wait until the API reports UP on /actuator/health
	@echo "Waiting for $(API_URL)/actuator/health ..."
	@for second in $$(seq 1 $(HEALTH_TIMEOUT_SECONDS)); do \
		if curl -fsS "$(API_URL)/actuator/health" 2>/dev/null | grep -q '"status":"UP"'; then \
			echo "SlotSnap is up."; \
			echo "  API       $(API_URL)"; \
			echo "  Swagger   $(API_URL)/swagger-ui.html"; \
			echo "  MailHog   http://127.0.0.1:8025"; \
			exit 0; \
		fi; \
		sleep 2; \
	done; \
	echo "The API did not become healthy in $(HEALTH_TIMEOUT_SECONDS)s. Recent logs:"; \
	$(COMPOSE) logs --tail 80 api; \
	exit 1

down: ## Stop the containers (data is kept)
	$(COMPOSE) down

restart: ## Rebuild and restart the API container only
	$(COMPOSE) up -d --build api
	@$(MAKE) --no-print-directory wait

logs: ## Follow the logs of every container
	$(COMPOSE) logs -f --tail 100

ps: ## Show container status
	$(COMPOSE) ps

smoke: ## Run the end-to-end smoke test against the running stack
	bash scripts/smoke-test.sh $(API_URL)

test: ## Unit tests only (no database needed)
	cd backend && $(MVN) -B test

integration: ## Unit tests plus integration tests (*IT, Testcontainers)
	cd backend && $(MVN) -B verify

verify: integration ## Alias for `make integration`

fmt: ## Apply the Java formatter (google-java-format)
	cd backend && $(MVN) -B spotless:apply

clean: ## Stop the containers and delete the database volume
	$(COMPOSE) down -v
