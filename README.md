# ShiftLimit

Minuteur Android hors ligne pour suivre une journée de travail, encadrer les pauses et être averti avant de dépasser son objectif.

## Utilisation

- Objectif journalier configurable, 8 h par défaut. Le compteur continue après l'objectif et affiche le dépassement.
- Pause courte rémunérée de 5, 10, 15 ou 20 minutes : le travail continue d'être compté et une alerte marque la fin.
- Pause déjeuner non comptabilisée : reprise après le minimum réglé (30 min par défaut), rappel à 60 min par défaut. Une interruption de travail fige la pause, et sa reprise continue le même décompte.
- Départ prévu avec 60 min de déjeuner anticipées par défaut ; la prévision s'ajuste à la durée réelle lorsque le déjeuner se termine.
- Alertes avant et à l'objectif avec cinq vibrations et un écran bleu au-dessus du verrouillage, actions depuis les notifications, remise à zéro à minuit et restauration après redémarrage. Une alerte non acquittée peut être rappelée toutes les deux minutes, avec une limite de 0 à 5 rappels dans les réglages (1 par défaut). L'écran d'alerte nécessite l'autorisation Android des notifications plein écran.
- Aucun compte, accès réseau, historique, publicité ou sauvegarde système.

## Développement

Ouvrir ce dossier dans Android Studio. Le projet utilise l'API Android 36, Java 17 ou plus, Gradle 8.11.1 et Android Gradle Plugin 8.9.2. Sur Windows avec JDK 21 :

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk-21.0.12'
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
.\gradlew.bat :app:connectedDebugAndroidTest
```

L'APK de test est `app/build/outputs/apk/debug/app-debug.apk`. Il garde l'identifiant `com.anthony.huitheures` pour mettre à jour l'ancienne version signée avec la même clé de débogage.

## Publication

Les éléments de fiche Play Store, les captures et la politique de confidentialité sont dans `release/`. Le bundle signé est `app/build/outputs/bundle/release/ShiftLimit-release-signed.aab`. Le script `release/build_signed.ps1` le régénère et le signe avec la clé de téléversement stockée dans `%USERPROFILE%\.android\ShiftLimit-upload.jks`. Le mot de passe est conservé dans `%USERPROFILE%\.android\ShiftLimit-upload-password.dpapi`, chiffré pour le compte Windows actuel. Sauvegarder la clé et exporter son mot de passe dans un gestionnaire de mots de passe avant publication : le fichier DPAPI seul n'est pas récupérable sur un autre PC.

Pour lire le mot de passe depuis ce compte Windows :

```powershell
$secure = Get-Content "$env:USERPROFILE\.android\ShiftLimit-upload-password.dpapi" | ConvertTo-SecureString
[System.Net.NetworkCredential]::new('', $secure).Password
```

Une version Play Store signée par une autre clé ne pourra pas remplacer directement l'APK de débogage installé sur le téléphone. La politique de confidentialité doit être hébergée sur une URL publique avant soumission, et cette URL ajoutée à la fiche Play Store.

Le prix de 0,99 € est une proposition commerciale ; il n'est pas configuré par le code. Vérifier les déclarations Play Console, notamment « Sécurité des données », l'accès aux alarmes exactes et l'autorisation des notifications plein écran, avant publication.

## Télécharger l’APK

L’APK Android signé est disponible dans les [Releases GitHub](https://github.com/anthonychaussin/ShiftLimit/releases).
Une installation existante signée avec une autre clé (par exemple l’APK de débogage) ne peut pas être mise à jour par cet APK.

## Licence

Le code est consultable mais n’est pas sous licence open source. L’utilisation de l’APK officiel est autorisée selon les conditions du fichier [LICENSE](LICENSE).
