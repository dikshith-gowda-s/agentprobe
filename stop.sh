#!/bin/zsh
# Stops KitePay (8080) and AgentProbe (8090)
lsof -ti:8080 -ti:8090 | xargs kill 2>/dev/null; echo "🛑 Stopped KitePay and AgentProbe"
