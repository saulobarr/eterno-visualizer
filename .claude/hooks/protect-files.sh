#!/usr/bin/env bash
# PreToolUse: never edit the verified Gradle wrapper (CI checks its SHA-256) or signing keys.
input=$(cat)
file=$(printf '%s' "$input" | jq -r '.tool_input.file_path // empty')
[ -n "$file" ] || exit 0
case "$file" in
  */gradle/wrapper/gradle-wrapper.jar|*/gradle/wrapper/gradle-wrapper.properties)
    echo "Bloqueado: o Gradle Wrapper 8.14.2 tem SHA-256 verificado no CI (decisão vinculante 5). Não edite." >&2; exit 2 ;;
  *.jks|*.keystore|*.p12)
    echo "Bloqueado: chaves de assinatura nunca entram no repositório nem são editadas aqui (docs/BETA_SIGNING_AND_BACKUP.md)." >&2; exit 2 ;;
esac
exit 0
