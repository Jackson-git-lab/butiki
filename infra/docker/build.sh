#!/usr/bin/env bash
# Construit une image de production : ./infra/docker/build.sh <nom> [options de docker build]
set -euo pipefail

name=${1:?"usage : $0 <gateway|identity|commerce|payments|notifications|backoffice|admin|landing|vitrine> [options]"}
shift

case $name in
  gateway | identity | payments | notifications) file=service args=(--build-arg "MODULE=$name") ;;
  commerce) file=service args=(--build-arg MODULE=commerce/app) ;;
  backoffice | admin) file=static args=(--build-arg "APP=$name") ;;
  landing) file=static args=(--build-arg APP=landing --build-arg OUTPUT=out --build-arg ROUTES=pages) ;;
  vitrine) file=vitrine args=() ;;
  *)
    echo "Image inconnue : $name" >&2
    exit 1
    ;;
esac

# Dans la CI, les services relisent le cache Maven : sans lui, chaque image retélécharge tout et Maven Central
# finit par refuser (429).
if [ "$file" = service ] && [ -n "${CI:-}" ]; then
  if [ -d "$HOME/.m2/repository" ]; then
    args+=(--build-context "m2=$HOME/.m2/repository")
  else
    echo "Cache Maven absent : les bibliothèques viendront de Maven Central." >&2
  fi
fi

cd "$(dirname "$0")/../.."
exec docker build -f "infra/docker/$file.Dockerfile" -t "butiki-$name" "${args[@]}" "$@" .
