#!/bin/sh
set -eu

fail() {
    printf '%s\n' "$1" >&2
    exit 1
}

[ "$#" -eq 0 ] || fail '不接受附加启动参数，请使用已审查的云端配置。'
[ "${SPRING_PROFILES_ACTIVE:-}" = 'prod' ] || fail '必须显式设置 SPRING_PROFILES_ACTIVE=prod。'

# 只输出缺失变量的名称，避免将连接串和密钥写入日志。
for name in MYSQL_JDBC_URL MYSQL_DATABASE MYSQL_USERNAME MYSQL_PASSWORD \
    REDIS_HOST REDIS_PASSWORD WX_MINIAPP_APP_ID WX_MINIAPP_SECRET \
    ENCRYPTOR_PASSWORD ADMIN_INITIAL_PASSWORD BACKEND_PUBLIC_URL ADMIN_UI_URL H5_PUBLIC_URL
do
    value=$(printenv "$name" || true)
    [ -n "$value" ] || fail "缺少必填环境变量：$name"
done

case "$MYSQL_JDBC_URL" in
    jdbc:mysql://*) ;;
    *) fail 'MYSQL_JDBC_URL 必须为经审查的 MySQL JDBC 连接串。' ;;
esac
for name in BACKEND_PUBLIC_URL ADMIN_UI_URL H5_PUBLIC_URL
do
    value=$(printenv "$name")
    case "$value" in
        https://?*) ;;
        *) fail "$name 必须使用 HTTPS。" ;;
    esac
done

port=${PORT:-48081}
case "$port" in
    *[!0-9]*|'') fail 'PORT 必须为有效端口号。' ;;
esac
[ "$port" -ge 1 ] && [ "$port" -le 65535 ] || fail 'PORT 必须在 1 到 65535 之间。'

# 显式指定配置位置，避免加载 JAR 外的开发配置；exec 保证停机信号到达 JVM。
exec java -jar /app/app.jar \
    --spring.profiles.active=prod \
    --spring.config.location=file:/app/config/application.yaml \
    --server.port="$port" \
    --yshop.security.mock-enable=false \
    --yshop.demo=false \
    --yshop.trade.order.online-payment-enabled=false
