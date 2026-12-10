{{- define "trading-platform.fullname" -}}
{{- .Release.Name | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "trading-platform.labels" -}}
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/part-of: trading-platform
{{- end -}}

{{- define "trading-platform.postgresHost" -}}
{{- if .Values.postgres.enabled -}}
{{ include "trading-platform.fullname" . }}-postgres
{{- else -}}
{{ required "postgres.externalHost is required when postgres.enabled=false" .Values.postgres.externalHost }}
{{- end -}}
{{- end -}}

{{- define "trading-platform.kafkaHost" -}}
{{ include "trading-platform.fullname" . }}-kafka
{{- end -}}

{{- define "trading-platform.kafkaBootstrap" -}}
{{- if .Values.kafka.enabled -}}
{{ include "trading-platform.kafkaHost" . }}:9092
{{- else -}}
{{ required "kafka.externalBootstrapServers is required when kafka.enabled=false" .Values.kafka.externalBootstrapServers }}
{{- end -}}
{{- end -}}