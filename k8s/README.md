# FinCore в Kubernetes (Docker Desktop + Helm)

Учебный конспект и инструкция по запуску. Здесь всё, что нужно, чтобы поднять
ядро FinCore в локальном Kubernetes: PostgreSQL, Redis, Kafka (KRaft) и 5 микросервисов.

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
- `values-local.secrets.yaml` — **не коммитится**, содержит пароли/JWT.
  Его можно создать из примера `values-local.secrets.example.yaml` или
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
| `secret.yaml` | Secret `fincore-secrets` (пароли, JWT) |
| `postgres.yaml` | ConfigMap с init-sql, Service `postgres`, StatefulSet + PVC |
| `redis.yaml` | Service `redis`, StatefulSet + PVC |
| `kafka.yaml` | Service `kafka`, StatefulSet + PVC (KRaft, без Zookeeper) |
| `avatar-pvc.yaml` | PVC `avatar-uploads` для аватаров identity-service |
| `services.yaml` | Deployment + Service для каждого микросервиса из `values.yaml` |

Важно: имена Service'ов совпадают с именами из `docker-compose.yml`
(`postgres`, `redis`, `kafka`, `identity-service`, `ledger-service`, ...),
поэтому DNS внутри кластера такой же и код сервисов менять не нужно.

Наружу (на `localhost:30080`) смотрит только `api-gateway` (Service типа NodePort).
Management-порты `8090-8094` доступны внутри кластера для будущего Prometheus.

## 3. Установка и проверка

```powershell
# 0. Один раз создать файл секретов из .env (он попадёт в .gitignore)
powershell -File .\k8s\fincore\scripts\secret-values-from-env.ps1

# 1. Проверить, что Helm корректно отрендерил манифесты (ничего не создаёт в кластере)
helm lint .\k8s\fincore -f .\k8s\fincore\values-local.yaml -f .\k8s\fincore\values-local.secrets.yaml
helm template fincore .\k8s\fincore -n fincore -f .\k8s\fincore\values-local.yaml -f .\k8s\fincore\values-local.secrets.yaml

# 2. Установить (создаст namespace fincore и все ресурсы)
helm upgrade --install fincore .\k8s\fincore -n fincore --create-namespace `
  -f .\k8s\fincore\values-local.yaml -f .\k8s\fincore\values-local.secrets.yaml

# 3. Смотреть, как поднимаются Pod'ы
kubectl get pods -n fincore -w

# 4. Логи конкретного Pod'а
kubectl logs -n fincore deploy/identity-service -f

# 5. Доступ к API Gateway
#    Вариант А: NodePort (если проброшен Docker Desktop)
curl http://localhost:30080/actuator/health
#    Вариант Б: port-forward (работает всегда)
kubectl port-forward -n fincore svc/api-gateway 8080:8080
curl http://localhost:8080/actuator/health
```

Полезные команды:

```powershell
kubectl get all -n fincore
kubectl describe pod -n fincore <pod-name>   # искать Events внизу
kubectl logs -n fincore <pod-name> --previous
kubectl exec -it -n fincore <pod-name> -- sh
helm list -n fincore
helm history -n fincore fincore
helm rollback -n fincore fincore 1
```

Удалить весь релиз (PVC от StatefulSet'ов Helm не удаляет — удалите namespace):

```powershell
helm uninstall fincore -n fincore
kubectl delete namespace fincore
```

## 4. Упражнения (попробовать самому)

1. Поменять `replicas: 1` → `2` у `api-gateway` в `values.yaml`, применить
   `helm upgrade ...` и увидеть два Pod'а.
2. Выключить `scheduler-service` (`enabled: false`), сделать `helm template` и
   убедиться, что его Deployment/Service исчезли из рендера.
3. Посмотреть `kubectl get svc -n fincore` и найти, у какого сервиса порт `9090`.
4. Найти в `values.yaml`, какие переменные являются секретами, и почему они не в
   ConfigMap.
5. Сделать `kubectl exec` в Pod `postgres` и проверить список баз:

```powershell
kubectl exec -it -n fincore postgres-0 -- psql -U postgres -l
```

## 5. Что дальше

- Ingress (маршрутизация HTTP снаружи) — после проверки NodePort/port-forward.
- Prometheus + Grafana в Kubernetes (сейчас конфиг Prometheus в `monitoring/`
  рассчитан на Docker Compose).
- ELK: Filebeat в Compose читает docker-логи, для Kubernetes нужен другой подход
  (например, Fluent Bit DaemonSet).
- Улучшение проб: отдельные liveness/readiness эндпоинты Spring Boot,
  чтобы падение БД не перезапускало Pod'ы бесконечно.
