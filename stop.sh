#!/bin/zsh
# Stops KitePay (8080) and AgentProbe (8090), and waits until both ports are free
lsof -ti:8080 -ti:8090 | xargs kill 2>/dev/null
for i in {1..30}; do lsof -ti:8080 -ti:8090 >/dev/null || break; sleep 1; done
echo "🛑 Stopped KitePay and AgentProbe"
