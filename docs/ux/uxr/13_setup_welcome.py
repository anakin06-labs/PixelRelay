# UXR chapter. Same form as 01_all.py.
CHAPTERS = [
('uxr-setup-welcome', 'Setup: Welcome', [('Setup', 'setup')], [
 ('What is on it', [
  ('UX-SWEL-01', 'Welcome uses the whole width. It has no left and right column.', '', ''),
  ('UX-SWEL-02', 'At the top stands the app\'s name, "PIXELRELAY", and under it the line "Your save follows you."', 'PR-SCREEN-1', ''),
  ('UX-SWEL-03', 'Under them is one scene in three columns of equal width: a handheld, Disko beside a server, a second handheld.', '', ''),
  ('UX-SWEL-04', 'Disko says "I\'m Disko."', 'PR-DISKO-3', ''),
  ('UX-SWEL-05', 'Under each of the three stands its numbered label, centered under its picture: 1 "YOU SAVE", 2 "IT\'S KEPT SAFE", 3 "READY WHEN YOU ARE". The columns are equal on both screens, however long a label is.', 'PR-SCREEN-1', ''),
  ('UX-SWEL-06', 'Bottom left the counter says "1 of 6" (UX-SUP-02).', 'PR-SETUP-1', ''),
  ('UX-SWEL-07', 'Bottom right stands the main button, "Start".', '', ''),
 ], [('setup', '1', 'Welcome')]),
 ('The main button', [
  ('UX-SWEL-08', '"Start" is lit from the moment the page opens, and the highlight is on it. It shows no letter (UX-SUP-20).', 'PR-SCREEN-7', ''),
  ('UX-SWEL-09', 'Welcome has one state. Nothing on it is checked, looked for or waited for.', '', ''),
 ]),
 ('What a press does', [
  ('UX-SWEL-10', 'A, or a tap on "Start": opens Access.', 'PR-SETUP-1', ''),
  ('UX-SWEL-11', 'Welcome has no Back button, and B does nothing on it. When setup was opened again from Settings, B on Welcome returns to Settings.', 'PR-SCREEN-7', ''),
  ('UX-SWEL-12', 'Welcome keeps the movement the app has. "Start" can be pressed at once and waits for no movement to end.', '', ''),
 ]),
 ('What it hands on, and what is not on it', [
  ('UX-SWEL-13', 'Welcome hands nothing on to Access. It asks for nothing and stores nothing.', '', ''),
  ('UX-SWEL-14', 'Welcome has no row, no card, no choice and no permission. It needs no internet and no server.', '', ''),
  ('UX-SWEL-15', 'Welcome names no emulator and no server software.', '', ''),
 ]),
]),
]
