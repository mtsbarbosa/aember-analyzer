#!/usr/bin/env python3
"""Appends the tag lines CardTagFileTest suggests for the WC cards that were just implemented.

Run `./gradlew test --tests '*CardTagFileTest'` first; this reads the failure message from the test report and appends
each suggested line to src/main/resources/catalog/card-tags.txt. Check the lines against the card text afterwards
(the suggestion is a starting point, WC_PLAN.md C3).
"""
import glob
import re
import sys
import xml.etree.ElementTree as ET

TAGS = 'src/main/resources/catalog/card-tags.txt'
lines = []
for f in glob.glob('build/test-results/test/*CardTagFileTest.xml'):
    for tc in ET.parse(f).getroot().iter('testcase'):
        if 'every catalog card has a line' not in tc.get('name'):
            continue
        for fl in tc.findall('failure'):
            msg = fl.get('message') or ''
            lines += re.findall(r'"([a-z0-9-]+(?: [A-Z_=0-9]+)*)"', msg.split('Expecting empty but was:')[-1])
have = {l.split()[0] for l in open(TAGS) if l.strip() and not l.startswith('#')}
new = [l for l in lines if l.split()[0] not in have]
if not new:
    sys.exit('nothing to add')
with open(TAGS, 'a') as out:
    out.write('\n'.join(new) + '\n')
print(f'added {len(new)} lines')
