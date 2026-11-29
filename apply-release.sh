#!/data/data/com.termux/files/usr/bin/bash
# Uso: copie release-update.zip e este script para a pasta do repositório e rode: bash apply-release.sh
cd "$(dirname "$0")"
unzip -o release-update.zip
git add -A
git commit -m "Build de release assinado, applicationId próprio, sem notificação espontânea" || echo "nada novo para commit"
git push || echo "Se foi rejeitado, rode: git push --force"
