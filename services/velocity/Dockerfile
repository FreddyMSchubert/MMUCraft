FROM itzg/mc-proxy:java25

ADD --checksum=sha256:6622980619aead6af068aa92cc4d0b2078c1e1e58720d17afde213149397c9df https://fill-data.papermc.io/v1/objects/6622980619aead6af068aa92cc4d0b2078c1e1e58720d17afde213149397c9df/velocity-4.3.2-SNAPSHOT-59.jar /image/velocity.jar
RUN chmod 755 /image && chmod 644 /image/velocity.jar \
    && gosu bungeecord sh -c 'test -s /image/velocity.jar && test -r /image/velocity.jar'

ENV TYPE=CUSTOM \
    CUSTOM_FAMILY=velocity \
    BUNGEE_JAR_FILE=/image/velocity.jar \
    MEMORY=512m \
    REPLACE_ENV_VARIABLES=TRUE \
    HEALTH_HOST=127.0.0.1 \
    SERVER_PORT=25565

ENV PLUGINS=https://cdn.modrinth.com/data/9eGKb6K1/versions/Ue35nhwF/voicechat-velocity-2.6.26.jar

COPY config /config
COPY plugin/build/libs/mmucraft-velocity-*.jar /plugins/mmucraft-velocity.jar
