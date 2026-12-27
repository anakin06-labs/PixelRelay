# UXR chapter. Same form as 01_all.py.
CHAPTERS = [
('uxr-setup-access', 'Setup: Access', [('Setup', 'setup'), ('the controller', 'controller')], [
 ('What is on it', [
  ('UX-SACC-01', 'Access is the second step, straight after Welcome. The heading is "ACCESS" and the counter says "2 of 6".', 'PR-SETUP-1', ''),
  ('UX-SACC-02', 'The rows stand in two groups, each under its name: "Required" with two rows, "Recommended" with three.', 'PR-SETUP-1.8', ''),
  ('UX-SACC-03', 'Required, first row: "Files", "Read saves and games".', 'PR-SETUP-1.8', ''),
  ('UX-SACC-04', 'Required, second row: "Background", "Sync while you play".', 'PR-SETUP-1.8, PR-SYNC-7', ''),
  ('UX-SACC-05', 'Recommended, first row: "Notifications", "When a save needs you".', 'PR-SETUP-1.8', ''),
  ('UX-SACC-06', 'Recommended, second row: "Over other apps", "Disko, while an emulator is open".', 'PR-SETUP-1.8, PR-DISKO-1', ''),
  ('UX-SACC-07', 'Recommended, third row: "Usage access", "Sync as soon as you close a game".', 'PR-SETUP-1.8', ''),
  ('UX-SACC-08', 'Each row has its own icon, its name, what the permission is for, and at its right end either a button or a tick.', 'PR-SCREEN-1', ''),
 ], [('setup', '2.1', 'Access: the rows to allow')]),
 ('The states of a row', [
  ('UX-SACC-09', 'A row that Android has not allowed yet has the button "Allow".', '', ''),
  ('UX-SACC-10', 'A row that Android has allowed has a green tick and no button.', 'PR-SCREEN-2', ''),
  ('UX-SACC-11', 'A row ticks itself as soon as Android reports the permission as allowed. The highlight then moves to the next row still open.', 'PR-SCREEN-2', ''),
 ]),
 ('What Disko says', [
  ('UX-SACC-12', 'Disko\'s line belongs to the row that is highlighted. It has one wording before the row is allowed and one after, so each permission is explained as the player reaches it.', 'PR-SETUP-1.8, PR-DISKO-3', ''),
  ('UX-SACC-13', 'Files. Before: "It\'s locked. I can\'t see your saves." After: "Open. I can see your saves."', 'PR-DISKO-3', ''),
  ('UX-SACC-14', 'Background. Before: "I fall asleep when your game starts." After: "I\'ll stay up."', 'PR-DISKO-3', ''),
  ('UX-SACC-15', 'Notifications. Before: "I wave, and nobody sees." After: "I\'ll send you a note."', 'PR-DISKO-3', ''),
  ('UX-SACC-16', 'Over other apps. Before: "I\'m stuck behind your game." After: "I\'ll peek over the edge."', 'PR-DISKO-3', ''),
  ('UX-SACC-17', 'Usage access. Before: "You stop, and I can\'t tell." After: "You stop, and I\'m off."', 'PR-DISKO-3', ''),
  ('UX-SACC-18', 'While the highlight is on Back or on "Next", Disko keeps the line he said last.', '', ''),
 ]),
 ('What a press does', [
  ('UX-SACC-19', 'A, or a tap, on a row with "Allow": Android asks for that permission, in its own question or on its own settings page.', 'PR-SETUP-1', ''),
  ('UX-SACC-20', 'The row\'s words and Disko\'s line say what the permission is for before Android asks.', 'PR-SETUP-1.8', ''),
  ('UX-SACC-21', 'A row that is ticked has nothing to press.', '', ''),
  ('UX-SACC-22', 'B: back to Welcome.', 'PR-SCREEN-7', ''),
  ('UX-SACC-23', 'A row that the player answered with no keeps "Allow" and gets no other mark. When Android no longer asks, "Allow" opens Android\'s own settings page for PixelRelay, where the permission is allowed.', '', ''),
 ]),
 ('The main button', [
  ('UX-SACC-24', 'The main button is "Next". It is dim while a row under "Required" is still open, as in drawing 2.1.', 'PR-SETUP-1.8', ''),
  ('UX-SACC-25', '"Next" lights up when both rows under "Required" are ticked. The rows under "Recommended" can be left open.', 'PR-SETUP-1.8', ''),
  ('UX-SACC-26', 'When the page opens, the highlight is on the first row still open, from the top (UX-SUP-26).', 'PR-SCREEN-7', ''),
  ('UX-SACC-27', 'When every row is ticked, the highlight moves to "Next" by itself (UX-SUP-30).', 'PR-SCREEN-7', ''),
  ('UX-SACC-28', 'A on "Next": opens Server.', 'PR-SETUP-1', ''),
 ]),
 ('What it hands on, memory, and what is not on it', [
  ('UX-SACC-29', 'With Files allowed, step 4 can read the games on the handheld without asking again.', 'PR-SETUP-1', ''),
  ('UX-SACC-30', 'Opened again, the page shows every allowed row with its tick at once. With all rows ticked the highlight is on "Next" (UX-SUP-34).', 'PR-SETUP-1.15', ''),
  ('UX-SACC-31', 'A permission under "Recommended" that was left open is listed in Settings, under Permissions, with the button "Allow" (UX-SET-26). The app does not ask for it by itself. Notifications is also row 3 of the Unlock page (UX-UNL-05).', '', ''),
  ('UX-SACC-32', 'Access needs no internet and no server.', '', ''),
  ('UX-SACC-33', 'Unlock is not on this page. It is offered on Your saves (UX-SSAV-17).', 'PR-SETUP-1, PR-SETUP-2', ''),
  ('UX-SACC-34', 'USB debugging is not on this page. It is asked for in step 4, where games move (UX-SLIB-45).', 'PR-SETUP-3', ''),
  ('UX-SACC-35', 'The page has no strip and nothing that it looks for. No folder is chosen here.', '', ''),
 ]),
]),
]
