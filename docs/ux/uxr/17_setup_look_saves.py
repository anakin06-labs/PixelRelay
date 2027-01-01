# UXR chapters. Same form as 01_all.py.
CHAPTERS = [
('uxr-setup-appearance', 'Setup: Appearance', [('Setup', 'setup'), ('the controller', 'controller')], [
 ('What is on it', [
  ('UX-SAPP-01', 'Appearance is the fifth step. The heading is "APPEARANCE", the line under it is "Both can be changed later in Settings", and the counter says "5 of 6".', 'PR-SETUP-1', ''),
  ('UX-SAPP-02', 'The first row is "Theme". At its right end one control holds two choices, "Dark" and "Light", and the chosen one is marked.', 'PR-SCREEN-6', ''),
  ('UX-SAPP-03', 'The second row is "Color". It holds eight round colors side by side, and the chosen one is marked.', 'PR-SCREEN-6', ''),
  ('UX-SAPP-04', 'Disko says "Pick my colors."', 'PR-DISKO-3', ''),
  ('UX-SAPP-05', 'The page has one state. It has no strip, and nothing on it is looked for or waited for.', '', ''),
 ], [('setup', '5', 'Appearance: theme and color')]),
 ('What a press does', [
  ('UX-SAPP-06', 'On "Theme" the player picks "Dark" or "Light". On "Color" the player picks one of the eight colors.', 'PR-SETUP-1.10', ''),
  ('UX-SAPP-07', 'The highlight moves onto the choices themselves. D-pad left and right moves between the two themes or between the eight colors. D-pad up and down moves between the two rows and the buttons at the foot. A, or a tap, picks the choice.', 'PR-SCREEN-7', ''),
  ('UX-SAPP-08', 'The page takes the picked theme and color at once, while the player is still on it.', 'PR-SCREEN-6', ''),
  ('UX-SAPP-09', 'Opened for the first time, the step marks the look the app has: "Dark" and the first color.', '', ''),
  ('UX-SAPP-10', 'B: back to Set up game library.', 'PR-SCREEN-7', ''),
 ]),
 ('The main button', [
  ('UX-SAPP-11', 'The main button is "Next". It is lit from the moment the page opens: the step asks for nothing, and both rows can be left as they are.', 'PR-SETUP-1.10', ''),
  ('UX-SAPP-12', 'When the page opens, the highlight is on "Next". There is one highlight (UX-ALL-12), and the step asks for nothing.', 'PR-SCREEN-7', ''),
  ('UX-SAPP-13', 'A on "Next": opens Your saves.', 'PR-SETUP-1', ''),
 ]),
 ('What it hands on, and what is not on it', [
  ('UX-SAPP-14', 'The theme and the color picked here are the look of the whole app from then on. Both can be changed in Settings.', 'PR-SCREEN-6', ''),
  ('UX-SAPP-15', 'Opened again, the step shows what was picked (UX-SUP-34).', 'PR-SETUP-1.15', ''),
  ('UX-SAPP-16', 'The step needs no internet and no server, and it has no other setting on it.', '', ''),
 ]),
]),
('uxr-setup-saves', 'Setup: Your saves', [('Setup', 'setup'), ('the controller', 'controller')], [
 ('What is on it', [
  ('UX-SSAV-01', 'Your saves is the sixth step. The heading is "YOUR SAVES", the line under it says what "Sync" does, "Uploads saves from this handheld and downloads newer ones from the server", and the counter says "6 of 6".', 'PR-SETUP-1', ''),
  ('UX-SSAV-02', 'The page is about one thing: the emulators, and whether their saves are synced. It has one strip that says where things stand, the emulators as cards, and the main button. Nothing else.', 'PR-SETUP-1', ''),
  ('UX-SSAV-03', 'An emulator\'s card is the same card as on Home: its logo, its name, its mark (UX-HOME-02). It is lower than there, so that two rows stand on the page. Four stand in a row on the wide screen and three on the nearly square one.', 'PR-SCREEN-3', ''),
  ('UX-SSAV-04', 'The layout never changes. Only the strip, the marks, Disko\'s line and the main button do.', 'PR-SCREEN-2', ''),
 ]),
 ('It opens (drawing 6.1)', [
  ('UX-SSAV-05', 'The page lists the emulators the app found on the handheld. The strip says how many, as in "10 emulators found".', 'PR-SETUP-3.14, PR-FIND-1', ''),
  ('UX-SSAV-06', 'No card has a mark yet, because nothing has been checked.', 'PR-SCREEN-2.2', ''),
  ('UX-SSAV-07', 'The page starts nothing by itself. The main button is "Sync", lit, with the highlight on it. Disko says "Ready when you are."', 'PR-SETUP-1.13, PR-SETUP-3.14', ''),
  ('UX-SSAV-08', 'When no emulator is found on the handheld, the strip says "No emulators found" and the page has no cards (drawing 6.7). The main button is "Done", lit, with the highlight on it. Disko says "No emulators here yet."', '', ''),
 ], [('setup', '6.1', 'It opens: the emulators found'), ('setup', '6.7', 'No emulators found, with Done')]),
 ('After Sync is pressed (drawing 6.2)', [
  ('UX-SSAV-09', 'A on "Sync" starts the first sync. The app looks through the emulators one after the other.', 'PR-SETUP-3', ''),
  ('UX-SSAV-10', 'The strip names the emulator in hand and which one it is of how many, as in "Azahar", "6 of 10", with the bar.', 'PR-SETUP-3', ''),
  ('UX-SSAV-11', 'Each card gains its mark as it is done: a green tick, a gray mark where the emulator has no save yet, or a red lock where Android locks its saves. The card in hand shows a turning mark. The cards not reached yet are dimmed and have no mark.', 'PR-SETUP-3, PR-SCREEN-3', ''),
  ('UX-SSAV-12', 'The main button reads "Syncing" and is dim. Disko says "Finding your saves."', 'PR-SCREEN-2', ''),
  ('UX-SSAV-13', 'When the server cannot be reached during the sync, the strip says "Server not reached", with no bar, and the main button is "Sync" again, lit, with the highlight on it (drawing 6.5). Every card has the mark it would have on Home, and none is dimmed. Back is lit again. Disko says "I can\'t reach your server." A on "Sync" tries again. Once the server answers and a look got through, the step has its result by itself (UX-SSAV-20). When the step is opened again after a sync that went through and the server is away, the strip, Disko and the cards say the same, but the main button is "Done", lit, with the highlight on it.', 'PR-SETUP-3.28', ''),
 ], [('setup', '6.2', 'Syncing, one emulator after the other'), ('setup', '6.5', 'Server not reached, with Sync')]),
 ('Ended, with emulators locked (drawing 6.3)', [
  ('UX-SSAV-14', 'Android locks the saves of every emulator that keeps them in its own app storage, all together. So it is said once, in the strip, as in "41 saves synced · 4 emulators locked by Android", with one button, "Unlock", for all of them.', 'PR-SETUP-2.1, PR-SETUP-1', ''),
  ('UX-SSAV-15', 'The locked emulators\' cards carry the red lock and cannot be pressed. The other cards carry their tick.', 'PR-SETUP-2.2, PR-SCREEN-3', ''),
  ('UX-SSAV-16', 'The highlight is on "Unlock". Disko says "Android locks some saves. Unlock them?"', 'PR-SCREEN-7', ''),
  ('UX-SSAV-17', 'A on "Unlock" opens the Unlock page (UX-UNL-01). It is done once and opens all the locked emulators.', 'PR-SETUP-2.1, PR-SETUP-1', ''),
  ('UX-SSAV-18', 'The main button is "Done". It is lit, without the highlight, and it works without Unlock.', 'PR-SETUP-1', ''),
  ('UX-SSAV-19', 'Back from the Unlock page with Unlock done, the page looks through the unlocked emulators by itself, as in drawing 6.2: the strip names the one in hand and its card shows the turning mark. Each card then has its mark, and the page is as in drawing 6.4.', 'PR-SETUP-2', ''),
 ], [('setup', '6.3', 'Ended, some emulators locked')]),
 ('Ended, with nothing locked (drawing 6.4)', [
  ('UX-SSAV-20', 'When the sync has ended and nothing is locked, or after Unlock, the strip says the result, as in "85 saves synced", with a green tick. Where saves were passed over, it says so (UX-SSAV-33).', 'PR-SCREEN-2', ''),
  ('UX-SSAV-21', 'Every card has its mark: a green tick, or the gray mark where the emulator has no save yet. The main button is "Done", lit, with the highlight on it. Disko says "All set. Saves sync by themselves now." He says it only when no save was passed over and no game on this handheld is missing on the server.', 'PR-SETUP-1.11', ''),
  ('UX-SSAV-22', 'The card of an emulator that has no save yet carries the gray mark, as on Home (UX-ALL-32), as in drawing 6.6. The strip counts the saves of the other emulators.', 'PR-SETUP-1.11, PR-SCREEN-3', ''),
  ('UX-SSAV-23', 'A save that needs a decision is not asked about here (drawing 6.8). Its emulator\'s card carries the red mark in place of its tick, as on Home (UX-ALL-32), and cannot be pressed. The strip says how it ended, as in "84 saves synced · 1 save not synced", with the red mark. The main button is "Done", lit, with the highlight on it. Disko says "One save needs you. I\'ll show you on Home." The choice is asked about on Home, right after, in the bottom card (UX-HOME-18).', 'PR-SETUP-1.12', ''),
  ('UX-SSAV-33', 'Saves that were passed over are counted in the strip, as in "84 saves synced · 2 saves not synced", with the gray mark in place of the green tick (drawing 6.9). Counted are saves of games that are on this device and on the server: the save or its emulator failed, or the save still waits. The main button is "Done", lit, with the highlight on it. Disko says "Saves sync by themselves now.", without "All set."', 'PR-SETUP-1.11, PR-SETUP-1.12', ''),
  ('UX-SSAV-34', 'While games on this handheld are missing on the server, nothing on the page says that all is set: no "All set." and no green tick in the strip. With no save synced the strip says "23 games · Missing on server" (drawing 6.10), and with some synced "84 saves synced · 23 games missing on server" (drawing 6.11). It has the gray mark and the button "Use helper", which has the accent and the highlight. An emulator whose games are all missing there has no mark on its card. "Done" is lit, without the accent. Disko says "Your server needs these games." When a save needs a decision as well, he says his line of it: "One save needs you. I\'ll show you on Home." (UX-SSAV-23).', 'PR-SETUP-1.11, PR-GAME-3.3', ''),
  ('UX-SSAV-35', 'A on "Use helper" there opens the helper\'s page (UX-SLIB-42). Back leads from it to Your saves again. When the server has more of this handheld\'s games than before, the main button is "Sync" again, with the highlight on it. Else the page stands as it was.', 'PR-SETUP-3.8', ''),
  ('UX-SSAV-36', 'When emulators are locked as well, Unlock comes first: the strip is that of UX-SSAV-14, with its button. The missing games are said once nothing is locked.', 'PR-SETUP-2.1, PR-SETUP-1.11', ''),
 ], [('setup', '6.4', 'Done: every card ticked'), ('setup', '6.10', 'Games missing on the server: the gray mark, with Use helper'), ('setup', '6.11', 'Some saves synced, and games missing on the server'), ('setup', '6.6', 'An emulator with no save yet: the gray mark'), ('setup', '6.8', 'A save needs a decision: the red mark, with Done'), ('setup', '6.9', 'Saves were passed over: the gray mark, with Done')]),
 ('What a press does', [
  ('UX-SSAV-24', 'A on "Done": setup ends and Home opens.', 'PR-SETUP-1', ''),
  ('UX-SSAV-25', 'B: back to Appearance. While the main button reads "Syncing", B does nothing (UX-SUP-33).', 'PR-SCREEN-7', ''),
  ('UX-SSAV-26', 'No card on this page can be pressed, locked or not. The highlight never stands on a card.', '', ''),
 ]),
 ('What it hands on, memory, and what is not on it', [
  ('UX-SSAV-27', 'Home, which follows, shows nothing that this step did not (UX-HOME-32).', 'PR-SETUP-3.16', ''),
  ('UX-SSAV-28', 'When "Done" is pressed without Unlock, the emulators that wait for it are named on Home, with "Unlock" once for all of them (UX-HOME-20).', 'PR-SETUP-1, PR-SETUP-2', ''),
  ('UX-SSAV-29', 'Opened again after the sync, the step shows the emulators with their marks and the result at once (UX-SUP-34).', 'PR-SETUP-1.15', ''),
  ('UX-SSAV-30', 'The page lists no game and no save file, and no folder is chosen on it.', 'PR-SETUP-1.6', ''),
  ('UX-SSAV-31', 'The page shows no time (UX-SUP-24). It counts emulators and saves.', 'PR-SCREEN-2.7', ''),
  ('UX-SSAV-32', 'An emulator that needs Unlock says so by its lock. No card tells the player to save once.', 'PR-SETUP-2.2', ''),
 ]),
]),
]
