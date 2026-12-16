#!/bin/sh
set -eu

orders_dir="src/main/java/com/example/app/orders"
products_dir="src/main/kotlin/com/example/app/products"

orders_references=$(grep -R -n -E 'com\.example\.app\.products\.' "$orders_dir" || true)
orders_violations=$(printf '%s\n' "$orders_references" | grep -v -E 'com\.example\.app\.products\.application\.port\.in\.(ProductCatalog|ProductSnapshot)' || true)
products_violations=$(grep -R -n -E 'com\.example\.app\.orders\.' "$products_dir" || true)

if [ -n "$orders_violations" ] || [ -n "$products_violations" ]; then
  printf '%s\n' "Cross-context dependency violations found:"
  [ -z "$orders_violations" ] || printf '%s\n' "$orders_violations"
  [ -z "$products_violations" ] || printf '%s\n' "$products_violations"
  exit 1
fi

printf '%s\n' "Module boundaries verified: Orders uses only the Products input port; Products does not depend on Orders."
