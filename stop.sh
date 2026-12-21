#!/bin/zsh
# Stops KitePay (8080) and AgentProbe (8090). Force-kills if they don't stop within 10 s.
lsof -ti:8080 -ti:8090 | xargs kill 2>/dev/null
for i in {1..10}; do lsof -ti:8080 -ti:8090 >/dev/null || break; sleep 1; done
lsof -ti:8080 -ti:8090 | xargs kill -9 2>/dev/null
sleep 1
echo "🛑 Stopped KitePay and AgentProbe"
