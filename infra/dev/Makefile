# Environnement de développement : `make help` pour la liste des commandes.
COMPOSE := docker compose

.PHONY: help env up down reset ps logs garage-init psql observabilite jeko

help: ## Affiche cette aide
	@grep -E '^[a-z-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  %-12s %s\n", $$1, $$2}'

env: ## Crée .env à partir de .env.example s'il n'existe pas
	@test -f .env || (cp .env.example .env && echo ".env créé")

up: env ## Démarre les dépendances et attend qu'elles soient saines
	$(COMPOSE) up -d --wait
	@./garage/init.sh

observabilite: env ## Démarre Prometheus, Loki, Tempo et Grafana (http://localhost:3001)
	$(COMPOSE) --profile observabilite up -d --wait

jeko: env ## Construit et démarre le faux Jèko (http://localhost:8090)
	$(COMPOSE) --profile jeko up -d --build --wait jeko

down: ## Arrête les conteneurs (les données sont conservées)
	$(COMPOSE) --profile observabilite --profile jeko down

reset: ## Arrête tout et supprime les données (bases, files, fichiers)
	$(COMPOSE) --profile observabilite --profile jeko down --volumes --remove-orphans

ps: ## État et santé des conteneurs
	$(COMPOSE) ps

logs: ## Suit les journaux (make logs s=postgres pour un seul service)
	$(COMPOSE) logs -f $(s)

garage-init: ## (Re)crée les clés S3 et les buckets (médias, factures)
	@./garage/init.sh

psql: ## Ouvre psql sur une base (make psql db=identity)
	$(COMPOSE) exec postgres psql -U $(or $(db),postgres) -d $(or $(db),postgres)
