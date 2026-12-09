import json
import xml.etree.ElementTree as ET
import re
import binascii

def cutNS(x):
    return x.partition('}')[-1]

def recurse(x,level=0):
    print('    '*level+cutNS(x.tag)+': '+x.text.strip())
    if len(x)>0:
        for child in x:
            recurse(child,level+1)

with open('output.json','r') as f:
    o1=json.load(f)
root=ET.fromstring(o1['simpleReport'])
recurse(root)
