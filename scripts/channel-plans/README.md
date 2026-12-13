# Plans de numérotation des chaînes

`free_plan.py` extrait la numérotation Freebox du **plan des chaînes officiel publié par Free**
(`https://www.free.fr/data/plan-des-chaines-freebox-tv.pdf`, version du 8 décembre 2026) vers
`apps/tv/core/model/src/main/resources/aura/channelplans/free.tsv`.

```sh
curl -sSLo plan.pdf https://www.free.fr/data/plan-des-chaines-freebox-tv.pdf
pdftotext -raw -f 2 plan.pdf plan.txt
python3 scripts/channel-plans/free_plan.py plan.txt > apps/tv/core/model/src/main/resources/aura/channelplans/free.tsv
```

Choix :
- seule la liste principale est gardée (les pages « packs » répètent des numéros) ;
- le bloc **Adulte (800)** est exclu ;
- les régions des chaînes étrangères ne sont pas conservées (non attribuables de façon fiable depuis le texte extrait) ;
- les numéros d'applications (60–92 : Netflix 63, Prime Video 64, Disney+ 65…) sont marqués `app`
  et reliés à la plateforme AURA correspondante.

La table ne contient que des numéros et des noms de chaînes ; aucun flux. Free met ce plan à jour
régulièrement : relancer le script et vérifier le diff avant de valider.
