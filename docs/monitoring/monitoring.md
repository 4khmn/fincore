# Мониторинг (Prometheus + Grafana)

## Компоненты

| Компонент | Порт на хосте | Назначение |
|-----------|---------------|------------|
| Prometheus | 9091 | Сбор и хранение метрик |
| Grafana | 3000 | Визуализация и дашборды |

Внутри compose-сети Prometheus доступен по адресу `http://prometheus:9090`, Grafana — по `http://grafana:3000`.

## Метрики сервисов

Каждый микросервис и API Gateway поднимает **Spring Boot Actuator** с индексом `micrometer-registry-prometheus` на отдельном управляющем порту, чтобы метрики не смешивались с бизнес-API:

| Сервис | Управляющий порт | Эндпоинт метрик |
|--------|------------------|-----------------|
| api-gateway | 8090 | `http://localhost:8090/actuator/prometheus` |
| identity-service | 8091 | `http://localhost:8091/actuator/prometheus` |
| ledger-service | 8092 | `http://localhost:8092/actuator/prometheus` |
| transfer-service | 8093 | `http://localhost:8093/actuator/prometheus` |
| scheduler-service | 8094 | `http://localhost:8094/actuator/prometheus` |

На управляющем порту открыты только эндпоинты `health`, `info` и `prometheus`. Доступ к `/actuator/**` не требует JWT-аутентификации (разрешён через `permitAll` в `SecurityConfig`).

## Прометеус

Конфиг: `monitoring/prometheus/prometheus.yml`.

- Интервал скрапинга: 15 секунд.
- Скрапит все 5 сервисов по именам Docker-контейнеров.
- Хранит данные в volume `prometheus_data`.

## Графана

Учётные данные задаются в `.env`:
- `GF_SECURITY_ADMIN_USER`
- `GF_SECURITY_ADMIN_PASSWORD`

Источник данных **Prometheus** подключается автоматически через provisioning: `monitoring/grafana/provisioning/datasources/datasource.yml`.

## Запуск

```bash
docker compose up -d --build
```

Перед первым запуском обязательно заполните `.env`:

```env
GF_SECURITY_ADMIN_USER=admin
GF_SECURITY_ADMIN_PASSWORD=your_password
```

## Что смотреть в первую очередь

- `http://localhost:9091` → **Status → Targets** — все 5 сервисов должны быть `UP`.
- `http://localhost:3000` — Grafana, источник Prometheus уже настроен.
- Ручная проверка метрик любого сервиса: `http://localhost:<управляющий-порт>/actuator/prometheus`.
