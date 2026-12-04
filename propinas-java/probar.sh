#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")"
sh ./mvnw test
if command -v node >/dev/null 2>&1; then
  node --test src/test/js/app.test.cjs
else
  printf '%s\n' 'Pruebas Java correctas. Instalá Node.js para ejecutar también las de la pantalla.'
fi
