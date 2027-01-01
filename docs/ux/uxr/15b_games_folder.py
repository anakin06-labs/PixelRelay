# UXR chapter. Same form as 01_all.py.
CHAPTERS = [
('uxr-setup-folder', 'Setup: Games folder', [('Setup', 'setup'), ('the controller', 'controller')], [
 ('What is on it', [
  ('UX-GFOL-01', 'Games folder is the first part of the fourth step, before Set up game library. The counter says "4 of 6".', 'PR-SETUP-1.4', ''),
  ('UX-GFOL-02', 'The heading is "GAMES FOLDER".', 'PR-SETUP-1.4', ''),
  ('UX-GFOL-03', 'The line under the heading is "Pick your games folder".', 'PR-SETUP-1.4', ''),
  ('UX-GFOL-04', 'Each folder that was found has a row of its own.', 'PR-GAME-1.1', ''),
  ('UX-GFOL-05', 'A row begins with the icon of its storage and "SD card" or "Internal".', 'PR-GAME-1.1', ''),
  ('UX-GFOL-06', 'After that stands the full path, as Android has it, as in "/storage/1A2B-3C4D/ROMs". No count of games stands on the row.', 'PR-GAME-1.1', ''),
  ('UX-GFOL-07', 'A path that is too long for one line goes on in a second one. It is never cut.', 'PR-GAME-1.1', ''),
  ('UX-GFOL-08', 'At the right end of a row stands "Select". On the folder that is picked a green tick stands in its place.', 'PR-GAME-1.1', ''),
  ('UX-GFOL-09', '"Browse" and "Rescan" stand at the top right, beside the heading, in this order and in the same place in every state.', 'PR-GAME-1.1', ''),
  ('UX-GFOL-10', 'At the foot stand Back at the left, with the letter B, and one button at the right.', 'PR-SCREEN-7.2', ''),
  ('UX-GFOL-11', 'Disko stands beside the row of books, as on Set up game library.', '', ''),
 ]),
 ('Several folders found', [
  ('UX-GFOL-12', 'None is ticked: every row has "Select".', 'PR-GAME-1.1', ''),
  ('UX-GFOL-13', 'The highlight is on the first row, and the "Select" of that row has the accent.', 'PR-SCREEN-7', ''),
  ('UX-GFOL-14', '"Next" is dim until a folder is picked.', 'PR-SETUP-1.4', ''),
  ('UX-GFOL-15', 'Disko says "Which is your games folder?"', 'PR-DISKO-3', ''),
 ], [('setup', '4.29', 'Several found, none picked')]),
 ('One is picked', [
  ('UX-GFOL-16', 'A, or a tap, on a row picks that folder: its "Select" becomes the green tick. The other rows have "Select".', 'PR-GAME-1.1', ''),
  ('UX-GFOL-17', 'A press on another row moves the tick there. One folder is ticked at a time.', 'PR-GAME-1.1', ''),
  ('UX-GFOL-18', '"Next" lights up, and the highlight goes to it.', 'PR-SCREEN-7', ''),
  ('UX-GFOL-19', 'Disko says "Got it."', 'PR-DISKO-3', ''),
 ], [('setup', '4.30', 'One is picked')]),
 ('Only one folder found', [
  ('UX-GFOL-20', 'It is ticked already.', 'PR-SETUP-1.4', ''),
  ('UX-GFOL-21', '"Next" is lit, with the highlight on it.', 'PR-SCREEN-7', ''),
  ('UX-GFOL-22', 'Disko says "Is this the right folder?"', 'PR-DISKO-3', ''),
 ], [('setup', '4.31', 'Only one found')]),
 ('While it searches', [
  ('UX-GFOL-23', 'The search begins by itself as the page is opened for the first time, and again with "Rescan".', 'PR-GAME-1.1', ''),
  ('UX-GFOL-52', 'While the first search runs the page has no rows yet, and "Next" is dim.', 'PR-SETUP-1.4', ''),
  ('UX-GFOL-24', '"Searching this handheld", with a moving bar, stands in the place of the line under the heading.', 'PR-SCREEN-2.5', ''),
  ('UX-GFOL-25', '"Browse" and "Rescan" are dim.', 'PR-SCREEN-2', ''),
  ('UX-GFOL-26', 'Until the search has ended the rows and the tick that were there stay, and "Next" stays as it was.', 'PR-SCREEN-2.10', ''),
  ('UX-GFOL-27', 'Disko says "Looking for games."', 'PR-DISKO-3', ''),
 ], [('setup', '4.32', 'After Rescan')]),
 ('No folder found', [
  ('UX-GFOL-28', 'The line under the heading is "No games folder found", and the page has no rows.', 'PR-SETUP-1.4', ''),
  ('UX-GFOL-29', '"Browse" has the accent and the highlight.', 'PR-SCREEN-7', ''),
  ('UX-GFOL-30', '"Skip" stands in the place of "Next".', 'PR-SETUP-3.10', ''),
  ('UX-GFOL-31', 'Disko says "Where is your games folder?"', 'PR-DISKO-3', ''),
 ], [('setup', '4.33', 'None found')]),
 ('What a press does', [
  ('UX-GFOL-32', '"Next" opens Set up game library.', 'PR-SETUP-1', ''),
  ('UX-GFOL-33', '"Skip" opens Set up game library, which offers "Create folder" (UX-SLIB-09).', 'PR-SETUP-3.20', ''),
  ('UX-GFOL-34', 'Back, and B, lead to Server.', 'PR-SCREEN-7', ''),
  ('UX-GFOL-35', '"Browse" opens the folder browser (UX-BROW-61).', 'PR-GAME-1.1', ''),
  ('UX-GFOL-36', '"Rescan" searches this handheld again. The rows are then the folders it found, and the ticked folder keeps its row. Any other folder picked with "Browse" has none any more.', 'PR-GAME-1.1', ''),
  ('UX-GFOL-37', 'Up from the first row moves the highlight to "Browse", and right from there to "Rescan".', 'PR-SCREEN-7', ''),
 ]),
 ('Which folders are listed', [
  ('UX-GFOL-40', 'One folder has one row, however its name is spelled.', 'PR-GAME-1.1', ''),
  ('UX-GFOL-41', 'A folder picked with "Browse" has its row in the list, with the tick. There is one such row at most: the next folder picked with "Browse" takes its place. A folder the search found keeps the one row it has.', 'PR-GAME-1.1', ''),
  ('UX-GFOL-42', 'When a folder above the games folder was picked in "Browse", as "/Emulation", the games folder inside it is taken, and its row shows that path.', 'PR-GAME-1.9', ''),
  ('UX-GFOL-43', 'When there are several games folders inside the picked one, all of them are listed and none is ticked.', 'PR-GAME-1.9', ''),
  ('UX-GFOL-44', 'When the folder of one console was picked, as "/ROMs/gba", the folder above it is taken, and its row shows that path.', 'PR-GAME-1.9', ''),
 ]),
 ('What it hands on, and memory', [
  ('UX-GFOL-53', 'The page is in setup alone. The folder picked on it is the main games folder: setup reads the games in this folder alone, and every new game goes into it (UX-SLIB-76). After setup the app finds other folders with games by itself (UX-SET-76).', 'PR-GAME-1.1, PR-GAME-1.4, PR-SETUP-1.4', ''),
  ('UX-GFOL-54', 'On a handheld that was set up before, the games folder that was the main one stays among the games folders in Settings when another is picked here. A folder that was picked and replaced again before setup went on does not.', 'PR-SETUP-1.4, PR-GAME-1.1', ''),
  ('UX-GFOL-46', 'Come back to from Set up game library, the page has its rows and the tick as they were. When setup is opened again, the page searches anew, and the picked folder is ticked still.', 'PR-SETUP-1.15', ''),
 ]),
]),
]
