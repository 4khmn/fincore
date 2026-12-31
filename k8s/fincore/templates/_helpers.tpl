{{/*
Общие метки для всех ресурсов чарта.
Вызывать так: {{- include "fincore.labels" $ | nindent 4 }}
*/}}
{{- define "fincore.labels" -}}
app.kubernetes.io/part-of: fincore
app.kubernetes.io/managed-by: {{ .Release.Service }}
helm.sh/chart: {{ .Chart.Name }}-{{ .Chart.Version }}
{{- end }}

{{/*
Имя общего ConfigMap с несекретными настройками.
*/}}
{{- define "fincore.configMapName" -}}
fincore-config
{{- end }}
