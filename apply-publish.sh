#!/data/data/com.termux/files/usr/bin/bash
# Uso: copie publish-update.zip e este script para a pasta do repositório e rode: bash apply-publish.sh
cd "$(dirname "$0")"
unzip -o publish-update.zip
git add -A
git commit -m "Workflow de release (APK assinado), notas da release e nome do repositório James4Android" || echo "nada novo para commit"
git push || echo "Se foi rejeitado, rode: git push --force"
echo
echo "Para publicar a release 1.0.0, rode:  git tag v1.0.0 && git push origin v1.0.0"
