#!/usr/bin/env bash
# Cambia la contraseña del usuario "gdi" de MySQL (la que usa el backend para entrar a la base).
# Se corre en las DOS máquinas, en este orden:
#   1) En la VM de MySQL:    sudo bash deploy/azure/cambiar-password.sh mysql
#      → genera una contraseña nueva, la aplica en MySQL y la muestra UNA vez.
#   2) En la VM del backend: sudo bash deploy/azure/cambiar-password.sh backend
#      → pide esa contraseña (no se ve al escribir), la guarda y reinicia el backend.
# No compartas la contraseña por chat: cópiala de una terminal a la otra.
set -euo pipefail
[ "$(id -u)" -eq 0 ] || { echo "Ejecuta con sudo." >&2; exit 1; }

case "${1:-}" in
mysql)
    NUEVA=$(openssl rand -base64 24 | tr -d '/+=' | cut -c1-24)
    HOSTS=$(mysql -u root -N -e "SELECT host FROM mysql.user WHERE user='gdi'")
    [ -n "$HOSTS" ] || { echo "No existe el usuario gdi en MySQL." >&2; exit 1; }
    for H in $HOSTS; do
        mysql -u root -e "ALTER USER 'gdi'@'$H' IDENTIFIED BY '$NUEVA';"
        echo "Contraseña cambiada para gdi@$H"
    done
    sed -i "s/^DB_PASS=.*/DB_PASS=$NUEVA/" /etc/gdi/mysql.env
    echo
    echo "Contraseña nueva (cópiala en la VM del backend; no la pegues en ningún chat):"
    echo "   $NUEVA"
    echo
    echo "El backend dejará de conectarse hasta que corras en su VM:  sudo bash deploy/azure/cambiar-password.sh backend"
    ;;
backend)
    CONFIG=/etc/gdi/backend.env
    [ -f "$CONFIG" ] || { echo "No existe $CONFIG: ¿es la VM del backend?" >&2; exit 1; }
    read -rsp "Contraseña nueva de MySQL (no se ve al escribir): " NUEVA; echo
    [ -n "$NUEVA" ] || { echo "No escribiste nada." >&2; exit 1; }
    set -a; . "$CONFIG"; set +a
    if ! MYSQL_PWD="$NUEVA" mysql --ssl-mode=REQUIRED -h "$DB_HOST" -u "$DB_USER" -e "SELECT 1" >/dev/null 2>&1; then
        echo "Esa contraseña no funciona con MySQL en $DB_HOST. No se cambió nada." >&2
        exit 1
    fi
    sed -i "s/^DB_PASS=.*/DB_PASS=$NUEVA/; s/^SPRING_DATASOURCE_PASSWORD=.*/SPRING_DATASOURCE_PASSWORD=$NUEVA/" "$CONFIG"
    systemctl restart gdi-backend
    echo "Listo: el backend usa la contraseña nueva. Estado: $(systemctl is-active gdi-backend)"
    ;;
*)
    echo "Uso: sudo bash deploy/azure/cambiar-password.sh mysql    (en la VM de MySQL, primero)"
    echo "     sudo bash deploy/azure/cambiar-password.sh backend  (en la VM del backend, después)"
    exit 1
    ;;
esac
