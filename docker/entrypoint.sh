#!/bin/sh
# NABDH_HOST      : address clients use to reach this container (RMI needs it), default localhost
# NABDH_DEMO_TIME : optional campus time for demos, e.g. MONDAY_09:30
OPTS="-Djava.rmi.server.hostname=${NABDH_HOST:-localhost} -Dnabdh.objectPort=1100"
if [ -n "$NABDH_DEMO_TIME" ]; then
  exec java $OPTS "-Dnabdh.demoTime=$NABDH_DEMO_TIME" -jar server.jar
fi
exec java $OPTS -jar server.jar
