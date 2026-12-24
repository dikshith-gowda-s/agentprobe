#!/bin/zsh
# Exports read-only report pages from the local AgentProbe into site/ (for GitHub Pages)
set -e
OUT=~/agentprobe/site
rm -rf $OUT/runs && mkdir -p $OUT/runs
curl -sf localhost:8090/runs | sed -e 's#href="/runs/\([0-9]*\)"#href="runs/\1.html"#g' > $OUT/history.html
for id in $(grep -o 'runs/[0-9]*\.html' $OUT/history.html | grep -o '[0-9]*' | sort -un); do
  curl -sf localhost:8090/runs/$id | sed -e 's#href="/runs"#href="../history.html"#g' > $OUT/runs/$id.html
done
curl -sf localhost:8090/agreement | sed -e 's#href="/runs/\([0-9]*\)"#href="runs/\1.html"#g' -e 's#<a href="/label">label more</a> · ##' -e 's#href="/runs"#href="history.html"#g' > $OUT/agreement.html
echo "✅ exported $(ls $OUT/runs | wc -l | tr -d ' ') run reports"
