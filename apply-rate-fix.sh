#!/data/data/com.termux/files/usr/bin/bash
# Uso: copie rate-fix.zip e este script para a pasta do repositório e rode: bash apply-rate-fix.sh
cd "$(dirname "$0")"
unzip -o rate-fix.zip
git add -A
git commit -m "Corrige travamento do JamesDSP ao trocar a taxa de amostragem (mutex recursivo)" || echo "nada novo para commit"
git push || echo "Se foi rejeitado, rode: git push --force"
