# Pipeline CI avec Jenkins — Semaine 2

## 1. Environnement mis en place

- Jenkins LTS (2.580.3), installe en mode standalone (`java -jar jenkins.war`), ecoutant uniquement en local (`127.0.0.1:8070`), sans toucher a une installation systeme existante.
- `JENKINS_HOME` pointe vers un dossier dedie, separe de tout autre projet.
- JDK utilise pour faire tourner Jenkins : JDK 21 deja present sur la machine.
- Outils configures dans *Global Tool Configuration* :
  - **JDK21** -> `JAVA_HOME` pointant vers l'installation JDK 21 existante (pas d'installation automatique).
  - **Maven3** -> installation automatique depuis Apache (version 3.10.3), geree par Jenkins lui-meme.
  - **Git (Default)** -> detecte automatiquement a l'installation du plugin Git.
- Plugins necessaires installes : plugins suggeres (dont Git) + **Maven Integration** installe separement via le gestionnaire de plugins.
- Securite : compte admin nomme cree via script d'initialisation, mot de passe genere aleatoirement, jamais ecrit en clair dans la configuration du job. Aucune information sensible ne transite par le code source ou l'historique Git.

## 2. Construction du job

### Etape 1 — build Maven sans gestion de version
Un job a d'abord ete configure **sans** connexion a Git, en pointant directement vers un `pom.xml` local, afin de verifier que Jenkins sait executer Maven correctement (etape de verification isolee). Resultat : `BUILD SUCCESS`.

### Etape 2 — connexion au depot Git
Le job a ensuite ete reconfigure avec une vraie *Gestion de code source* Git, pointant vers :
`https://github.com/terravidhal/devops-s2-marsile-vidhal-nguea-elame.git` (branche `*/main`).

A chaque build, la console affiche clairement :
- l'URL du depot clone,
- la branche suivie,
- le commit exact checkout (hash + message), par exemple : `Checking out Revision 71ff777... (refs/remotes/origin/main)`,
- le resultat Maven (`BUILD SUCCESS` / `BUILD FAILURE`).

### Etape 3 — declenchement automatique
Deux declencheurs ont ete actives en parallele :
- **Construire periodiquement** : planning `H * * * *` (environ une fois par heure).
- **Scrutation de l'outil de gestion de version (Poll SCM)** : planning `H/2 * * * *` (verification toutes les ~2 minutes).

### Etape 4 — provoquer puis corriger un echec
Un commit a volontairement casse un test (`assertEquals(6, app.add(2, 3))` au lieu de `5`), puis a ete pousse sur GitHub.
- Le Poll SCM a detecte le changement et declenche automatiquement un build qui a echoue (`BUILD FAILURE`), avec un message d'erreur precis : `expected: <6> but was: <5>` a la ligne concernee du test.
- Le test a ensuite ete corrige et repousse : le build suivant, declenche a nouveau par le Poll SCM, est revenu au vert (`BUILD SUCCESS`).

## 3. Difference entre declenchement planifie et scrutation SCM

- **Construire periodiquement (timer)** : le build se lance a intervalles fixes, que le code ait change ou non. Utile pour des verifications regulieres (ex. tests de non-regression nocturnes), mais peut déclencher des builds inutiles si rien n'a change, et retarde la detection d'un probleme jusqu'a la prochaine echeance.
- **Scrutation SCM (Poll SCM)** : Jenkins interroge le depot a intervalle regulier mais ne lance un build **que si** un nouveau commit est detecte. C'est plus reactif qu'un simple timer et evite les builds inutiles, mais reste moins immediat qu'un webhook (notification push depuis Git), puisqu'il y a toujours un delai d'attente jusqu'au prochain cycle de scrutation.

## 4. Pourquoi un retour rapide (fast feedback) est precieux

Detecter une regression quelques minutes apres un `git push`, plutot que des jours plus tard, change completement la facon de corriger un bug : le contexte du changement est encore frais, le diff en cause est petit et facile a isoler, et l'erreur n'a pas eu le temps de se propager dans d'autres branches ou d'impacter d'autres personnes. Le cycle casser -> detecter -> corriger teste ici (commit cassant un test, detection automatique par Poll SCM, correction, nouveau build vert) montre concretement cette boucle courte. Sans integration continue, cette meme erreur aurait pu rester invisible jusqu'a une verification manuelle bien plus tardive, avec un cout de correction beaucoup plus eleve. Automatiser la compilation et les tests a chaque changement transforme donc la qualite du code d'une verification ponctuelle en une garantie continue.

## 5. Questions de validation

**1. Role de `JENKINS_HOME` ?**
C'est le dossier qui contient toute la configuration et l'etat de Jenkins (jobs, plugins, utilisateurs, historique des builds, workspaces). Le separer du reste du systeme permet d'isoler completement l'installation et de la deplacer ou sauvegarder facilement.

**2. Pourquoi verifier la compatibilite Jenkins/Java ?**
Jenkins (le controleur) et les plugins ont des versions minimales de Java requises pour fonctionner correctement. Une version trop ancienne ou trop recente peut empecher le demarrage de Jenkins ou casser certains plugins (c'est d'ailleurs explicitement signale dans le tableau de bord Jenkins : avertissement "Java 21 end of life in Jenkins").

**3. Difference entre le Java qui fait tourner Jenkins et celui qui compile le projet ?**
Ce sont deux usages independants : le premier est utilise par le processus Jenkins lui-meme (`java -jar jenkins.war`), le second est celui declare dans l'outil "JDK" du job (ou dans le `pom.xml`) pour compiler et executer le code du projet. Rien n'empeche d'avoir des versions differentes entre les deux, tant que chacune respecte ses propres contraintes de compatibilite.

**4. Pourquoi ne jamais ecrire les identifiants directement dans le job ou le code source ?**
Parce que la configuration des jobs et le code source peuvent etre lus, exportes ou partages (capture d'ecran, export de configuration, depot public). Stocker un secret en clair l'expose durablement, y compris dans l'historique Git. Jenkins fournit un magasin de *Credentials* dedie, chiffre, qui permet d'injecter un identifiant au moment du build sans jamais l'ecrire en clair.

**5. Role du plugin Maven Integration ?**
Il permet a Jenkins de comprendre nativement un projet Maven : execution des cibles Maven via l'outil configure, lecture du `pom.xml`, et (dans sa version avancee) suivi fin des modules et des artefacts generes.

**6. Quelle information relie un build Jenkins a une version Git precise ?**
Le hash du commit (SHA) checkout avant le build, visible dans la console (`Checking out Revision ...`) et dans les informations Git du build ("Git Build Data"). C'est cette information qui permet de savoir exactement quel code a ete teste.

**7. Difference entre un build planifie et un build declenche par detection de commit ?**
Un build planifie se lance a une heure/frequence fixe independamment du code. Un build declenche par detection de commit (Poll SCM ou webhook) ne se lance que lorsqu'un changement reel est detecte sur le depot, ce qui le rend plus pertinent pour une boucle de retour rapide.

**8. Quelle information verifier en premier en cas d'echec de build ?**
Le message d'erreur et le point d'arret exact dans la console (par exemple la ligne `[ERROR] ... expected: <X> but was: <Y>` pour un test, ou une erreur de compilation). C'est cette information precise, et non le statut global "FAILURE", qui indique ou chercher la cause reelle.
