# UXR chapter. Same form as 01_all.py.
CHAPTERS = [
('uxr-home', 'Home', [('Home', 'home'), ('the emulator card', 'home-card'), ('the look, with a sample', 'look')], [
 ('What is on it', [
  ('UX-HOME-01', 'The first card is "Last played": the game\'s cover, its name, its mark, and "Last played" with the time. It leaves out the emulator and the device.', 'PR-SCREEN-5', ''),
  ('UX-HOME-02', 'After it comes one card for each emulator: the emulator\'s icon on a plate, under it the name, then the mark with its words (UX-ALL-62).', 'PR-SCREEN-5', ''),
  ('UX-HOME-03', 'Every emulator\'s card has one form, in the grid and in the carousel; "Last played" lies wide in both, so that a game is never taken for an emulator. Everything in a card is centered. An emulator\'s plate is a soft tint of its icon\'s own color. An emulator\'s card shows no box art; "Last played" is the one card with box art.', 'PR-SCREEN-6.1', ''),
  ('UX-HOME-04', 'In the grid four cards stand in a row on the wide screen. "Last played" is two cards wide.', '', ''),
  ('UX-HOME-05', 'In the grid three cards stand in a row on the nearly square screen.', '', ''),
  ('UX-HOME-06', 'The emulator cards stand in the order of the list of supported emulators.', '', ''),
  ('UX-HOME-07', 'A card never changes its place, also when its emulator is uninstalled (UX-HOME-43). When an emulator needs the player, its mark turns red and says "Not synced" where it stands.', '', ''),
 ], [('home-card', '1', 'The card, in its states'), ('home', '1', 'Grid view, at rest'), ('home', '8', 'Grid view on the nearly square screen: three cards in a row')]),
 ('Carousel view', [
  ('UX-HOME-08', 'Home opens as the carousel: the same cards, one at a time, moving left and right. The first stop is "Last played", a wide card, then the emulators.', 'PR-SCREEN-5.4', ''),
  ('UX-HOME-09', 'The card in the middle is large. An emulator\'s card there adds how many games were played in it and its last save.', '', ''),
  ('UX-HOME-10', 'Left and right move one card. Dots under the cards show the place.', '', ''),
  ('UX-HOME-11', 'One control, View, switches between carousel and grid (Select). The view the player chose is kept.', 'PR-SCREEN-5.4, PR-SCREEN-7', ''),
 ], [('home', '3', 'Carousel view, as Home opens'), ('home', '11', 'The same on the nearly square screen'), ('home', '12', 'An emulator in the middle, with Last played at its side')]),
 ('Scrolling', [
  ('UX-HOME-12', 'In the grid the cards scroll up and down, below the bar (UX-ALL-06, UX-ALL-07).', '', ''),
  ('UX-HOME-13', 'Cards that do not fit are cut off at the foot of the screen and scroll up.', '', ''),
 ]),
 ('What a press does', [
  ('UX-HOME-14', 'Last played: opens that game\'s page.', '', ''),
  ('UX-HOME-15', 'An emulator\'s card: opens the emulator, on its Played tab. One that is not installed asks whether to hide it (UX-HOME-46).', '', ''),
  ('UX-HOME-16', 'Search (Y): opens Search, which looks through the games of every emulator (UX-HOME-35).', 'PR-GAME-5', ''),
  ('UX-HOME-17', 'Disko, top left: nothing, as on every page (UX-ALL-51).', 'PR-DISKO-3.1', ''),
 ]),
 ('The bottom card on Home', [
  ('UX-HOME-18', 'Two different saves of a game. The card shows the game and "Two different saves". To press: the two saves. A save held back comes up in the same card, with its reason as the first line (UX-GAME-31).', 'PR-SAFE-2', ''),
  ('UX-HOME-19', 'No server connected. "Server" and "Not connected", then "Not synced" and "Connect your server". To press: Connect, which opens the server step of setup.', 'PR-SETUP-1', ''),
  ('UX-HOME-20', 'An emulator locked by Android. The emulator, "Not synced". To press: Unlock, once for all of them.', 'PR-SETUP-2, PR-SETUP-1', ''),
  ('UX-HOME-21', 'An emulator\'s save folder is to be chosen. The emulator, "Not synced". To press: Choose.', 'PR-FIND-7.2', ''),
  ('UX-HOME-22', 'No games folder is set. "Games not found". To press: Choose.', '', ''),
  ('UX-HOME-23', 'The app may not run in the background. "Sync stops in games". To press: Allow, which opens Android\'s own screen for it.', 'PR-SYNC-7.2', ''),
  ('UX-HOME-24', 'The server cannot be reached. "Server not reached", "Saves sync when it is back". Nothing to press.', 'PR-SYNC-4', ''),
  ('UX-HOME-25', 'A save is moving. The game, "Uploading" with its bar. Nothing to press. At the end the card says "Synced" for a moment and goes.', 'PR-SYNC-5', ''),
  ('UX-HOME-26', 'When several apply, they come in the order above, one at a time (UX-ALL-37).', 'PR-SCREEN-2', ''),
 ], [('home', '2', 'Emulators locked: red marks, and the bottom card with Unlock')]),
 ('What is not on Home', [
  ('UX-HOME-27', 'No status line and no list of the latest saves that moved.', 'PR-SCREEN-2', ''),
  ('UX-HOME-28', 'What the app did by itself and only reports, and downloads that failed, are in Activity.', 'PR-SCREEN-2', ''),
  ('UX-HOME-29', 'No list of games. Games are inside their emulators.', 'PR-SCREEN-5', ''),
  ('UX-HOME-30', 'No count of games that are missing on the server.', 'PR-GAME-3', ''),
 ]),
 ('Empty and first moments', [
  ('UX-HOME-31', 'An emulator that has no save yet has a gray mark with "No save yet" (UX-ALL-32).', 'PR-SCREEN-3', ''),
  ('UX-HOME-32', 'Opened for the first time after setup, Home shows nothing that setup\'s last step did not.', 'PR-SETUP-3.16', ''),
  ('UX-HOME-33', 'With no emulator found on the handheld, Home shows no cards. The bottom card says "No emulators found" and has nothing to press.', '', ''),
  ('UX-HOME-34', 'Before any game was played there is no "Last played" card, and the emulator cards start first.', '', ''),
 ], [('home', '6', 'No emulator found'), ('home', '7', 'Before any game was played')]),
 ('Search', [
  ('UX-HOME-35', 'Search takes the place of the tabs, as it does inside an emulator (UX-EMU-37). Disko, Search and View keep their places. The results stand under it as game cards, grouped under each emulator\'s name, with played games first in each group.', '', ''),
  ('UX-HOME-36', 'The emulators\' names stand in the order of Home\'s cards (UX-HOME-06). An emulator with no result is not named.', '', ''),
  ('UX-HOME-37', 'A result is the game\'s card as in its emulator\'s grid (UX-EMU-09). A on it opens that game\'s page in that emulator.', 'PR-SCREEN-7', ''),
  ('UX-HOME-38', 'Search on Home finds the games on this device. A game that is only on the server is found under its emulator\'s "On server" tab, where it is downloaded (UX-EMU-28).', 'PR-GAME-5.1', ''),
  ('UX-HOME-39', 'The search field ends in a cross that carries B. One press of B, also while the keyboard is up, or a tap on the cross, closes Search and brings the tabs back.', 'PR-SCREEN-7', ''),
  ('UX-HOME-40', 'Before anything is typed the place of the results shows "Results appear here, played games first". When nothing is found it shows "No results" (UX-EMU-38, UX-EMU-78). While the games are still being read it shows "Reading your games" with the moving bar (UX-ALL-66).', '', ''),
 ], [('home', '9', 'Search open, with results under each emulator\'s name')]),
 ('An emulator whose sync is switched off', [
  ('UX-HOME-41', 'An emulator whose sync is switched off carries a gray pause mark with "Sync off" on its card, where it stands. The other cards keep their marks.', 'PR-FIND-6.1', ''),
  ('UX-HOME-42', 'No bottom card comes up on Home for an emulator whose sync is switched off. It is turned on again on its own page (UX-EMU-81) or in its settings.', 'PR-FIND-6', ''),
 ], [('home', '10', 'One emulator switched off: the gray pause mark')]),
 ('An emulator that is not installed', [
  ('UX-HOME-43', 'When an emulator is uninstalled, its card stays in its place in both views. The icon and the plate are gray, and in the place of the mark stand a gray struck-through mark and "Not installed". It has no tick.', 'PR-MATCH-5.3', ''),
  ('UX-HOME-44', 'In the middle of the carousel the card adds how many games were played in it and "saves on your server", as in "2 games · saves on your server", in the place of the last save.', 'PR-MATCH-5.4', ''),
  ('UX-HOME-45', 'A round minus stands on the card\'s top right corner, half outside it. It is there only while the highlight is on the card.', 'PR-MATCH-5.3', ''),
  ('UX-HOME-46', 'A on the card, or a tap on the minus, asks whether to hide it. The card opens no page.', 'PR-MATCH-5.3, PR-MATCH-5.6', ''),
  ('UX-HOME-47', 'The question is in the form of a warning: it names the emulator, says that its saves stay, and offers "Cancel" and "Hide", with "Cancel" highlighted first. "Hide" takes the card away and deletes nothing. B is "Cancel".', 'PR-MATCH-5.3, PR-MATCH-5.4', ''),
  ('UX-HOME-48', 'Installed again, the emulator has its card in its place as before, whether it was hidden or not.', 'PR-MATCH-5.7', ''),
  ('UX-HOME-49', 'No bottom card and no notification speaks of an emulator that is not installed, and Search does not look through its games.', 'PR-MATCH-5.6', ''),
 ], [('home', '13', 'Carousel view: an emulator that is not installed, with the minus'), ('home', '14', 'Grid view: the same'), ('home', '15', 'The question before its card is hidden')]),
]),
]
