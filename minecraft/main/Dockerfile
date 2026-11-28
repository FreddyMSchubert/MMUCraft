FROM itzg/minecraft-server:java25

# https://docker-minecraft-server.readthedocs.io/en/latest/variables/
ENV EULA=TRUE
ENV TYPE=FABRIC
ENV VERSION=26.3
ENV FABRIC_LOADER_VERSION=0.20.1
ENV ICON=/server-icon.jpg
ENV OVERRIDE_ICON=TRUE

COPY mod/build/libs/*.jar /mods/
COPY config /config/config
COPY advent-rewards /config/advent-rewards
COPY datapacks/bacap-inventory-check /config/world/datapacks/bacap-inventory-check
COPY server.properties.generated /defaults/server.properties
COPY server-icon.jpg /server-icon.jpg
