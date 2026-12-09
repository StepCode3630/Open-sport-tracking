function creerQuestionnaireSSMAP() {
  const form = FormApp.create('Comment suis-tu tes sorties sportives ?', false);
  form
    .setDescription(
      'Ce questionnaire de 4 minutes m’aide à comprendre comment tu prépares, suis et revis tes sorties. ' +
      'Tu peux répondre même si tu n’utilises aucune application. ' +
      'Aucun nom ni e-mail n’est demandé. Évite d’indiquer une adresse ou un lieu de départ précis dans les réponses libres.'
    )
    .setCollectEmail(false)
    .setLimitOneResponsePerUser(false)
    .setPublishingSummary(false)
    .setProgressBar(true)
    .setConfirmationMessage('Merci ! Tes réponses aideront à choisir les premières fonctions de l’application.');

  function choix(titre, options, autre = false) {
    return form.addMultipleChoiceItem()
      .setTitle(titre)
      .setChoiceValues(options)
      .showOtherOption(autre)
      .setRequired(true);
  }

  function cases(titre, options, autre = false) {
    return form.addCheckboxItem()
      .setTitle(titre)
      .setChoiceValues(options)
      .showOtherOption(autre);
  }

  form.addSectionHeaderItem().setTitle('Tes habitudes');

  choix('À quelle fréquence fais-tu des sorties sportives en extérieur ?', [
    'Plusieurs fois par semaine', 'Environ une fois par semaine',
    'Une à trois fois par mois', 'Moins d’une fois par mois', 'Jamais'
  ]);

  cases('Quelles activités pratiques-tu en extérieur ?', [
    'Vélo', 'Course à pied', 'Marche ou randonnée'
  ], true);

  choix('Quel téléphone utilises-tu principalement ?', [
    'Android', 'iPhone', 'Autre téléphone ou aucun'
  ]);

  cases('Quels outils utilises-tu pour préparer, enregistrer ou consulter tes sorties ?', [
    'Strava', 'Komoot', 'Garmin Connect', 'Google Maps ou Plans',
    'Une montre ou un compteur GPS sans application'
  ], true).setHelpText('Tu peux laisser cette question vide si tu n’utilises aucun outil.');

  form.addParagraphTextItem()
    .setTitle('Repense à ta dernière sortie. Qu’as-tu fait avant, pendant et après ?')
    .setHelpText('Quelques mots suffisent. Si quelque chose t’a manqué ou t’a compliqué la tâche, raconte-le.');

  form.addPageBreakItem().setTitle('Ce qui te servirait');

  cases('Quelles fonctions te donneraient le plus envie d’essayer une nouvelle app ?', [
    'Enregistrer une sortie GPS, avec pause et reprise',
    'Préparer ou suivre un itinéraire sur une carte',
    'Consulter les statistiques et les graphiques d’une sortie',
    'Suivre ma progression par semaine, par mois ou sur une période choisie',
    'Revoir mon trajet en 3D, avec le relief et les noms de lieux',
    'Partager une image du trajet, avec des statistiques au choix',
    'Importer mes anciennes sorties ou mes fichiers GPX'
  ], true)
    .setHelpText('Choisis jusqu’à trois réponses. Laisse vide si aucune ne t’intéresse.')
    .setValidation(FormApp.createCheckboxValidation()
      .setHelpText('Choisis au maximum trois réponses.')
      .requireSelectAtMost(3)
      .build());

  cases('Quels chiffres regardes-tu ou aimerais-tu voir en premier ?', [
    'Distance parcourue', 'Temps actif', 'Vitesse ou allure actuelle',
    'Vitesse ou allure moyenne', 'Dénivelé positif',
    'Distance restante jusqu’à destination'
  ], true);

  choix('Quand tu partages une sortie, quel format te convient le mieux ?', [
    'Une image du tracé avec quelques chiffres',
    'Une image du tracé seul',
    'Une vidéo qui rejoue le parcours',
    'Un fichier GPX pour refaire le parcours',
    'Un lien vers la sortie',
    'Je ne partage pas mes sorties'
  ], true);

  choix('Si tu changeais d’application, quand voudrais-tu récupérer tes anciennes sorties ?', [
    'Dès le premier jour, c’est indispensable pour moi',
    'Plus tard, après avoir essayé l’application',
    'Je n’ai pas besoin de les récupérer',
    'Je n’ai pas de sorties à transférer'
  ]);

  form.addPageBreakItem().setTitle('Connexion et confidentialité');

  choix('Lors de tes sorties, à quelle fréquence manques-tu d’une connexion Internet utilisable ?', [
    'Souvent', 'Parfois', 'Rarement', 'Jamais', 'Je ne sais pas'
  ]);

  cases('Que voudrais-tu pouvoir faire en mode avion ?', [
    'Enregistrer ma sortie et consulter mes chiffres en direct',
    'Voir la carte si la région a été téléchargée',
    'Suivre un itinéraire préparé à l’avance',
    'Rechercher une destination et recalculer un itinéraire',
    'Revoir une sortie avec la carte et le relief'
  ], true).setHelpText('Tu peux laisser cette question vide si tu n’en as pas besoin.');

  choix('Pour demander un itinéraire à vélo, quel fonctionnement te conviendrait le mieux ?', [
    'Télécharger la région une fois, puis calculer les itinéraires sur le téléphone, même hors ligne',
    'Calculer l’itinéraire tout de suite en ligne, en envoyant le départ et la destination au service',
    'Pouvoir choisir entre les deux',
    'Je n’utiliserais pas cette fonction',
    'Je ne sais pas'
  ]);

  choix('Quelle importance accordes-tu au fait que tes sorties enregistrées restent sur ton téléphone ?', [
    'Indispensable', 'Important', 'Peu important', 'Sans importance', 'Je ne sais pas'
  ]);

  form.addParagraphTextItem()
    .setTitle('Y a-t-il un besoin important que ce questionnaire n’aborde pas ?')
    .setHelpText('Tu peux aussi préciser le nom d’une application dont tu voudrais récupérer les sorties.');

  console.log('Lien de modification du brouillon : ' + form.getEditUrl());
}
