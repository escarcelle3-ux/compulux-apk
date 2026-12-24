# Compulux APK — étape 1 (base)

App Android d'impression — version de base : écran d'accueil Compulux + chaîne de build cloud GitHub.
Les modules **impression OTG**, **licence** et **essai** seront ajoutés aux étapes suivantes.

## Comment obtenir l'APK (sans rien installer sur ton PC)

1. Va sur **https://github.com/new** (connecté avec le compte **escarcelle3-ux**).
   - Repository name : `compulux-apk`
   - Mets-le en **Private**
   - Clique **Create repository**.

2. Sur la page du dépôt vide, clique **« uploading an existing file »** (ou **Add file → Upload files**).
   - **Glisse-dépose TOUT le contenu** de ce dossier (garde les sous-dossiers `app/` et `.github/`).
   - En bas, clique **Commit changes**.

3. Le build démarre tout seul. Onglet **Actions** → tu vois « Build Compulux APK » tourner (quelques minutes).

4. Quand c'est ✅ vert :
   - Onglet **Releases** (à droite) → dernière release → télécharge **`Compulux.apk`** directement sur ton **téléphone**.
   - Sur le téléphone : autorise « installer depuis cette source » si demandé, puis installe.

## Si le build est ❌ rouge

Ouvre le build dans **Actions**, clique sur l'étape rouge, copie le message d'erreur et envoie-le moi — je corrige le fichier concerné.

## Ce que fait l'app à cette étape

- Elle s'ouvre sur l'écran Compulux (style sombre + marque).
- Les boutons (PDF / Texte / Photo / Imprimer) affichent « à venir » — normal, c'est la base.
- Objectif : valider que **ton téléphone installe bien un APK construit dans le cloud**.
