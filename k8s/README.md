# FinCore в Kubernetes (Docker Desktop + Helm)

Учебный конспект и инструкция по запуску. Здесь всё, что нужно, чтобы поднять
FinCore в локальном Kubernetes: PostgreSQL, Redis, Kafka (KRaft), 5 микросервисов,
мониторинг (Prometheus + Grafana), логирование (Elasticsearch + Kibana + Filebeat)
и единый вход через Ingress.

## 1. Включить Kubernetes в Docker Desktop

1. Docker Desktop → **Settings** → **Kubernetes** → отметить **Enable Kubernetes**.
2. **Apply & restart**, дождаться зелёного статуса Kubernetes.
3. Переключить контекст kubectl на встроенный кластер Docker Desktop:

```powershell
kubectl config get-contexts
kubectl config use-context docker-desktop
kubectl get nodes
```

Ожидаемый результат: одна нода `docker-desktop` в статусе `Ready`.
Если контекста `docker-desktop` нет — Kubernetes ещё не включён.

## 2. Что такое Helm в нашем случае

Helm — это «пакетный менеджер» Kubernetes. Мы пишем **шаблоны**
(`k8s/fincore/templates/*.yaml`) с подстановками `{{ ... }}` и **значения**
(`values.yaml`). Helm рендерит из них обычные Kubernetes-манифесты и применяет их.

«Профили» в Helm — это просто разные файлы значений:

```powershell
helm upgrade --install fincore .\k8s\fincore -n fincore --create-namespace `
  -f .\k8s\fincore\values-local.yaml `
  -f .\k8s\fincore\values-local.secrets.yaml
```

- `values.yaml` — базовые значения (несекретные).
- `values-local.yaml` — переопределения для локального окружения (их можно
  переписать своими значениями; в будущем можно добавить `values-prod.yaml`).
- `values-local.secrets.yaml` — **не коммитится**, содержит пароли/JWT/креды
  Grafana. Его можно создать из примера `values-local.secrets.example.yaml` или
  сгенерировать из корневого `.env`:
  `powershell -File k8s\fincore\scripts\secret-values-from-env.ps1`.

### Про `.env` и секреты

- `.env` (и `*/​.env`) остаются нужны **только Docker Compose** — Compose сам
  читает их и пробрасывает в контейнеры. Kubernetes про `.env` ничего не знает.
- В `values.yaml` секретов нет: Helm-шаблон создаёт Secret `fincore-secrets`
  из `secrets.data`, которые приходят из отдельного gitignored-файла
  `values-local.secrets.yaml` (передаётся вторым `-f`).
- Несекретные настройки (Kafka, Redis, TTL и т.п.) лежат в `config` в
  `values.yaml` и попадают в ConfigMap `fincore-config`.
- В проде вместо gitignored-файла используют внешний secret manager,
  Sealed Secrets или SOPS — но принцип тот же: секреты не в git.

Не путайте с **Spring-профилями** (`local`, `test` в коде сервисов): это разные
уровни. Helm-профиль выбирает, *что и с какими настройками развернуть*,
Spring-профиль — *как ведёт себя приложение*. При необходимости Spring-профиль
задаётся переменной окружения `SPRING_PROFILES_ACTIVE` в `values.yaml`
(сейчас сервисы используют профиль по умолчанию `local`).

### Что уже в чарте

| Файл шаблона | Что создаёт |
|---|---|
| `configmap.yaml` | общий ConfigMap `fincore-config` (несекретные env) |
| `secret.yaml` | Secret `fincore-secrets` (пароли, JWT, Grafana) |
| `postgres.yaml` | ConfigMap с init-sql, Service `postgres`, StatefulSet + PVC |
| `redis.yaml` | Service `redis`, StatefulSet + PVC |
| `kafka.yaml` | Service `kafka`, StatefulSet + PVC (KRaft, без Zookeeper) |
| `avatar-pvc.yaml` | PVC `avatar-uploads` для аватаров identity-service |
| `services.yaml` | Deployment + Service (и `*-management`) для каждого микросервиса |
| `ingress.yaml` | 4 Ingress-правила: `/api`, `/grafana`, `/prometheus`, `/kibana` |
| `prometheus.yaml` | ConfigMap со scrape-конфигом, Service, Deployment, PVC |
| `grafana.yaml` | ConfigMap с datasource, Service, Deployment, PVC |
| `elasticsearch.yaml` | Service + StatefulSet + PVC (single-node, security off) |
| `kibana.yaml` | Service + Deployment, Kibana под subpath `/kibana` |
| `filebeat.yaml` | ServiceAccount/RBAC, ConfigMap, DaemonSet (читает логи подов) |

Важно: имена Service'ов совпадают с именами из `docker-compose.yml`
(`postgres`, `redis`, `kafka`, `identity-service`, `ledger-service`, ...),
поэтому DNS внутри кластера такой же и код сервисов менять не нужно.

Наружу через Ingress-контроллер смотрит только:
`/api` → `api-gateway`, `/grafana`, `/prometheus`, `/kibana`.
Сами микросервисы, БД и gRPC-порт `ledger-service:9090` имеют тип `ClusterIP`
и снаружи недоступны. Management-порты `8090–8094` вынесены в отдельные
`*-management` Service'ы типа `ClusterIP` — их читает Prometheus.

## 3. Установка и проверка

### 3.0. Один раз: Ingress-контроллер NGINX

Ingress-правило — это только маршрут; трафик с хоста в кластер принимает
контроллер. В Docker Desktop его ставим Helm'ом:

```powershell
helm repo add ingress-nginx https://kubernetes.github.io/ingress-nginx
helm repo update
helm upgrade --install ingress-nginx ingress-nginx/ingress-nginx `
  -n ingress-nginx --create-namespace --wait
kubectl get pods,svc -n ingress-nginx
```

У Service `ingress-nginx-controller` EXTERNAL-IP будет `localhost`, порт `80`
(на Docker Desktop LoadBalancer работает как localhost).

### 3.1. Секреты и релиз FinCore

```powershell
# 0. Один раз создать файл секретов из .env (он попадёт в .gitignore)
powershell -File .\k8s\fincore\scripts\secret-values-from-env.ps1

# 1. Проверить, что Helm корректно отрендерил манифесты (ничего не создаёт в кластере)
helm lint .\k8s\fincore -f .\k8s\fincore\values-local.yaml -f .\k8s\fincore\values-local.secrets.yaml
helm template fincore .\k8s\fincore -n fincore -f .\k8s\fincore\values-local.yaml -f .\k8s\fincore\values-local.secrets.yaml

# 2. Установить/обновить (создаст namespace fincore и все ресурсы)
helm upgrade --install fincore .\k8s\fincore -n fincore --create-namespace `
  -f .\k8s\fincore\values-local.yaml -f .\k8s\fincore\values-local.secrets.yaml `
  --wait --timeout 6m

# 3. Смотреть, как поднимаются Pod'ы
kubectl get pods -n fincore -w

# 4. Логи конкретного Pod'а
kubectl logs -n fincore deploy/identity-service -f
```

Если поменяли конфиг Prometheus или Filebeat (`templates/prometheus.yaml` /
`templates/filebeat.yaml` или список сервисов в `values.yaml`), Helm обновит
ConfigMap, но поды не перезапустятся сами (config смонтирован через `subPath`):

```powershell
kubectl rollout restart deploy/prometheus ds/filebeat -n fincore
```

### 3.2. Адреса после запуска

Всё доступно через `http://localhost` (Ingress, порт 80):

| Что | URL | Как зайти |
|---|---|---|
| API Gateway | `http://localhost/api/v1/...` | как раньше через Postman (без `:30080`) |
| Grafana | `http://localhost/grafana/` | `admin` / `admin` (из `.env`, `GF_SECURITY_ADMIN_*`) |
| Prometheus | `http://localhost/prometheus/` | без логина; `Targets` → все 6 job'ов `UP` |
| Kibana | `http://localhost/kibana/` | без логина (security отключён) |
| Elasticsearch | внутри кластера `elasticsearch:9200` | снаружи только `kubectl port-forward` |

Примеры проверки:

```powershell
# API отвечает через Ingress (405/401/400 — норма, главное не Connection refused)
curl.exe -i -X POST http://localhost/api/v1/auth/login `
  -H "Content-Type: application/json" -d '{\"username\":\"denis\",\"password\":\"StrongPassword123\"}'

# Actuator health — management-порт наружу не торчит, смотрим через port-forward
kubectl port-forward -n fincore svc/api-gateway-management 8090:8090
# в другом терминале:
curl.exe http://localhost:8090/actuator/health
```

Kibana: заходим в **Discover** → **Create data view** →
index pattern `fincore-logs-*`, time field `@timestamp`.
Filebeat собирает логи 5 сервисов (не инфраструктуры), кладёт в индекс
`fincore-logs-YYYY.MM.DD`.

### 3.3. Ежедневный цикл разработки в Kubernetes

Короткий путь — скрипт-помощник `k8s/scripts/redeploy.ps1`:

```powershell
# Поменяли код одного сервиса — собрать образ и перезапустить только его
.\k8s\scripts\redeploy.ps1 identity-service

# Поменяли код в нескольких/всех сервисах
.\k8s\scripts\redeploy.ps1

# Поменяли шаблоны чарта или values*.yaml — применить через helm
.\k8s\scripts\redeploy.ps1 -HelmOnly
```

Под капотом обычные команды:

```powershell
# 1. Пересобрать локальный образ (тег тот же: fincore-identity-service:latest)
docker build -f identity-service\Dockerfile -t fincore-identity-service:latest .

# 2. Перезапустить Deployment (kubelet возьмёт свежий локальный образ,
#    т.к. imagePullPolicy: IfNotPresent)
kubectl rollout restart deploy/identity-service -n fincore
kubectl rollout status deploy/identity-service -n fincore

# 3. Смотреть логи
kubectl logs -n fincore deploy/identity-service -f
```

Важно: после `docker build` с тем же тегом `latest` просто `helm upgrade` поды не
перезапустит — нужен `kubectl rollout restart`. Если меняли чарт/values — наоборот,
нужен `helm upgrade` (`-HelmOnly`).

Kubernetes и Docker Compose — альтернативы для локального запуска, одновременно
их держать не нужно (особенно тяжело с ELK). Compose удобен для быстрой разработки
приложения без инфраструктурных задач, Kubernetes — когда проверяете Ingress,
Prometheus/Grafana, ELK, поведение подов и т.п.

Как это выглядит в CI (когда появится):

1. CI собирает и тестирует проект (`mvn test`, `docker build`).
2. Образ пушится в registry с уникальным тегом (например, git SHA):
   `ghcr.io/<org>/fincore-identity-service:$GIT_SHA`.
3. CI обновляет релиз: `helm upgrade --install fincore ... -f values-prod.yaml
   --set services.identity-service.image.repository=ghcr.io/<org>/fincore-identity-service
   --set services.identity-service.image.tag=$GIT_SHA`.
4. Кластер сам тянет новый образ из registry; секреты в CI берутся из
   GitHub Secrets/Vault/Sealed Secrets, а не из `values-local.secrets.yaml`.

Полезные команды:

```powershell
kubectl get all -n fincore
kubectl get ingress,svc,pvc -n fincore
kubectl describe pod -n fincore <pod-name>   # искать Events внизу
kubectl logs -n fincore <pod-name> --previous
kubectl exec -it -n fincore <pod-name> -- sh
helm list -n fincore
helm history -n fincore
helm rollback fincore 1 -n fincore
```

Удалить весь релиз (PVC от StatefulSet'ов Helm не удаляет — удалите namespace):

```powershell
helm uninstall fincore -n fincore
kubectl delete namespace fincore
```

## 4. Упражнения (попробовать самому)

1. Поменять `replicas: 1` → `2` у `api-gateway` в `values.yaml`, применить
   `helm upgrade ...` и увидеть два Pod'а (и два endpoint'а у Service).
2. Выключить `scheduler-service` (`enabled: false`), сделать `helm template` и
   убедиться, что его Deployment/Service исчезли из рендера.
3. Временно выключить ELK в `values-local.yaml`:
   ```yaml
   logging:
     elasticsearch:
       enabled: false
     kibana:
       enabled: false
     filebeat:
       enabled: false
   ```
   и посмотреть, что тяжёлые поды исчезли, а приложение работает. Потом вернуть.
4. Найти в `values.yaml`, какие переменные являются секретами, и почему они не в
   ConfigMap.
5. В Prometheus открыть **Status → Targets** и найти, откуда Prometheus узнал
   адреса `*-management:809x` (подсказка: `templates/prometheus.yaml`).
6. Сделать `kubectl exec` в Pod `postgres` и проверить список баз:

```powershell
kubectl exec -it -n fincore postgres-0 -- psql -U postgres -l
```

7. Посмотреть `kubectl get ingress -n fincore` и найти в `templates/ingress.yaml`,
   почему `/grafana` и `/kibana` передаются без `rewrite-target`, а `/prometheus` — с ним.

## 5. Что было не так и как чинили (заметки)

- **Сервисы падали один раз при первом старте.** В Kubernetes нет `depends_on`:
  `identity/transfer/scheduler` стартовали раньше Postgres и получали отказ
  подключения; kubelet перезапустил их, и они поднялись. В будущем лечится
  `initContainers` с ожиданием Postgres/Redis/Kafka.
- **Kafka висела `0/1`.** В KRaft однонодовая Kafka ходит на `kafka:9093`, а
  Service по умолчанию не пускает трафик на не готовый Pod — замкнутый круг.
  Исправлено `publishNotReadyAddresses: true` + увеличен `timeoutSeconds` проб
  (JVM-скрипт стартует ~1.8 сек, дефолтный таймаут 1 сек).
- **`api-gateway` management-порт утекал наружу.** NodePort пробрасывает все
  порты Service; management-порты вынесены в отдельные ClusterIP Service'ы.
- **Filebeat в Docker Desktop не видел логи.** В Docker Desktop поды Kubernetes —
  это Docker-контейнеры, а `/var/log/pods/.../0.log` — симлинки на
  `/var/lib/docker/containers/...`; пришлось смонтировать эту директорию.
  Плюс Filebeat 8 по умолчанию пытался создать data stream — отключили шаблон
  (`setup.template.enabled: false`), и логи пишутся в обычный индекс.

## 6. Что дальше

- `initContainers` для ожидания Postgres/Redis/Kafka — чтобы не было рестартов
  при первом старте.
- `NetworkPolicy` (на Docker Desktop не применяются, но пригодятся для
  настоящего кластера): закрыть gRPC 9090 и Postgres для всех, кроме нужных подов.
- TLS/HTTPS через cert-manager и Ingress с реальным доменом.
- Grafana dashboards как code (provisioning из ConfigMap), алерты Prometheus.
- Resource requests/limits по результатам нагрузки, HPA для api-gateway.
- CI/CD: сборка образов, пуш в registry, `helm upgrade --install` в пайплайне.
