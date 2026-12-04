#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")"
sh ./mvnw clean package "$@"
printf '%s\n' 'Listo: target/propinas.jar'
