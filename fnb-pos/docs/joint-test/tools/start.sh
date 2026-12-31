#!/bin/sh
# 联调用后端：127.0.0.1:8095，库在本次专用的 MySQL(3399)。用法：start.sh [首次建交易/会员库时带 --shop.trade.flyway.enabled=true 等]
S=__JOINT_DIR__; R=$S/run; J=$HOME/.local/opt/jdk-21.0.13+9/Contents/Home/bin/java
u() { echo "jdbc:mysql://127.0.0.1:3399/$1?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8"; }
[ -f $R/keys ] || (umask 077; { echo "K1=$(openssl rand -base64 32)"; echo "K2=$(openssl rand -base64 32)"; echo "TC=$(( $(od -An -N4 -tu4 /dev/urandom) % 900000 + 100000 ))"; echo "TP=Jt-$(openssl rand -hex 6)"; } > $R/keys)
. $R/keys
mkdir -p $R/storage
export SHOP_DB_PASS=shop SHOP_DEFAULT_MARKET=TW SHOP_REGISTRATION_MARKETS=TW,CN SHOP_SMS_STUB=true SHOP_MAIL_STUB=true SHOP_PUSH_STUB=true SHOP_WX_STUB=true \
  SHOP_OPS_SECOND_FACTOR=off SHOP_STORAGE_ROOT=$R/storage SHOP_TOKEN_STORE=db SHOP_SESSION_DIR=$R/sessions SHOP_MANAGEMENT_SIGNING_KEY=$K1 SHOP_NOTIFY_CRED_KEY=$K2 \
  SHOP_SERVICE_DB_URL="$(u fnbjoint_service)" SHOP_SERVICE_DB_USER=shop SHOP_SERVICE_DB_PASS=shop SHOP_SERVICE_DB_POOL=20 SHOP_REALTIME_ENABLED=true SHOP_RATE_LIMIT_ENABLED=false
cd $R
nohup $J -Xmx1500m -Duser.timezone=UTC -jar $S/src/backend/shop-app/target/shop-app-0.1.0-SNAPSHOT.jar --spring.profiles.active=api,ops --server.port=8095 --server.address=127.0.0.1 \
  --spring.datasource.url="$(u fnbjoint)" --spring.datasource.username=shop --spring.datasource.password=shop --spring.datasource.hikari.maximum-pool-size=20 --shop.outbox.sources.platform.mode=unified \
  --spring.flyway.enabled=false --server.tomcat.accesslog.enabled=true --server.tomcat.accesslog.directory=__JOINT_DIR__/run/log --server.tomcat.accesslog.prefix=access --server.tomcat.accesslog.buffered=false '--server.tomcat.accesslog.pattern=%t %m %U%q %s %Dus' \
  --shop.datasources.memberdb.url="$(u fnbjoint)" --shop.datasources.memberdb.username=shop --shop.datasources.memberdb.password=shop \
  --shop.modules.member-marketing.datasource=memberdb \
  --shop.services.targets.PAY=http://127.0.0.1:8098 --shop.services.targets.PLATSTORE=http://127.0.0.1:8098 --shop.services.internal-token=local-joint-test-token-0123456789 --shop.nacos.enabled=false \
  --shop.food.enabled=true --shop.food.migration.mode=migrate \
  --shop.food.station-publication-enabled=true --shop.food.menu-publication-enabled=true --shop.food.bundle-publication-enabled=true --shop.food.recipe-publication-enabled=true --shop.food.business-close.enabled=true --shop.food.takeaway-postpay-enabled=true --shop.print.enabled=true --shop.pay.acquiring.mode=v2 --shop.payment-collections.enabled=true --shop.payment-collections.environment=SANDBOX --shop.payment-collections.secret=$(cat __JOINT_DIR__/run/pushkey) --shop.payment-collections.cursor-secret=$(cat __JOINT_DIR__/run/pushkey) \
  --shop.inventory.stock-authority=PLATFORM --shop.food.local-stock.enabled=true --shop.inventory.service.base-url= \
  --shop.beauty.enabled=false --commerce.enabled=true --commerce.store-creation.enabled=true --commerce.access.active-key-id=local --commerce.access.keys.local=$K2 --commerce.catalog.enabled=true --shop.modules.foundation.datasource=platform --shop.commerce.mall.gateway-signing-key=$K1 --shop.nearpay.store-sync.enabled=false --shop.invoice.stub.enabled=true --shop.seed.enabled=true \
  --neargo.secret.env=SANDBOX --neargo.secret.flyway.enabled=true --neargo.secret.datasource.share-primary=true '--neargo.secret.master-keys[0].alias=local-pay' '--neargo.secret.master-keys[0].namespace=PAY' "--neargo.secret.master-keys[0].material=$K1" '--neargo.secret.master-keys[0].active=true' \
  --shop.auth.test-identity.enabled=true --shop.auth.test-identity.code=$TC --shop.auth.test-identity.password=$TP \
  "$@" > $R/log/app.log 2>&1 &
echo $! > $R/app.pid; echo "app pid $!"
