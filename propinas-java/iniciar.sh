#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")"
sh ./mvnw -q -DskipTests package
exec java -jar target/propinas.jar "$@"
