#!/data/data/com.termux/files/usr/bin/bash
# Uso: copie autoeq-fix.zip e este script para a pasta do repositório e rode: bash apply-autoeq-fix.sh
cd "$(dirname "$0")"
unzip -o autoeq-fix.zip
git add -A
git commit -m "AutoEQ: buscar no repositório público do AutoEQ (o servidor do RootlessJamesDSP recusa outros apps)" || echo "nada novo para commit"
git push || echo "Se foi rejeitado, rode: git push --force"
