# UXR chapter. Same form as 01_all.py.
CHAPTERS = [
('uxr-cards', 'When a card is made', [('the bottom card', 'bottom-card'), ('how a state reaches the player', 'reach')], [
 ('What makes a card', [
  ('UX-CARD-01', 'A card is never made by a page. A check of the saves makes it. A page or Disko only shows what the last check left.', 'PR-SCREEN-2', ''),
  ('UX-CARD-02', 'Opening PixelRelay starts no check. The server is asked whether a save changed, and a check follows only when one did. Syncing happens around the emulator: while it is open, and in the seconds after it is left.', 'PR-SYNC-2.4, PR-SYNC-1', ''),
 ]),
 ('What starts a check, and where the player is then', [
  ('UX-CARD-03', 'The emulator writes a save. The player is in the game.', 'PR-SYNC-2.3', ''),
  ('UX-CARD-04', 'The emulator is left. The player is just out of the game.', 'PR-SYNC-2.1', ''),
  ('UX-CARD-05', 'An emulator is opened. The player is in the emulator.', 'PR-SYNC-2', ''),
  ('UX-CARD-06', 'Another handheld says it uploaded a save. The player can be anywhere, and is often not at this handheld.', 'PR-SYNC-2', ''),
  ('UX-CARD-07', 'The handheld wakes, or its network comes back, and the server says a save changed. The player has just picked it up.', 'PR-SYNC-2.4', ''),
  ('UX-CARD-08', 'The safety check, every 15 minutes. The player can be anywhere.', 'PR-SYNC-1', ''),
  ('UX-CARD-09', 'The Sync button. The player is at Disko, or on the last step of setup.', 'PR-DISKO-1.3', ''),
 ]),
 ('Each card: when it is made, and where the player meets it first', [
  ('UX-CARD-10', '"Save found", "Uploading", then "Synced": made by a write, or by leaving the emulator. Met first at Disko.', 'PR-SYNC-5', ''),
  ('UX-CARD-11', 'A newer save, with Restart: made when another handheld\'s save arrives while this emulator is open. Met first at Disko.', 'PR-DISKO-1.5', ''),
  ('UX-CARD-12', 'Two different saves: made by the first check after a handheld that was offline is back. Met first at Disko, on opening the game.', 'PR-SAFE-2', ''),
  ('UX-CARD-13', 'A save that is held back: made by a write, or by leaving the emulator. Met first at Disko.', 'PR-SAFE-3.1', ''),
  ('UX-CARD-14', '"Downloading": made when the player starts a download. Met first on the app\'s pages.', 'PR-GAME-4', ''),
  ('UX-CARD-15', 'The game is still open: made when the player pressed Restore. Met first on the app\'s pages.', 'PR-SAFE-5', ''),
  ('UX-CARD-16', 'The server is not reached for longer than a short break, or a sync failed also when it was tried again: made by any check. Met wherever the player looks.', 'PR-SYNC-4.1', ''),
  ('UX-CARD-22', '"Update ready": made when the project\'s page names a newer version. It is asked once a day at most, when the app is looked at, and never while a game runs. Met first on Home.', 'PR-PROJECT-4.1', ''),
 ]),
 ('What follows for every page', [
  ('UX-CARD-17', 'Disko is the first place for every card about a save. The app\'s pages are the second door to the same card, in the same form.', 'PR-DISKO-1', ''),
  ('UX-CARD-18', 'The app\'s pages are the first place only for what the player starts there: Download, Restore, Delete.', '', ''),
  ('UX-CARD-19', 'No page is built around a decision about a save. Two different saves and a save held back are in the bottom card, never above a list. The choice is answered on the card itself, wherever the card comes up: on Disko, on Home, on the game\'s page.', 'PR-SAFE-2.2', ''),
  ('UX-CARD-20', 'Where Disko may not appear over the emulator, a choice that waits is a notification. A press on it opens the game\'s page, where the bottom card holds the choice (UX-NOTE-09).', 'PR-DISKO-2.2', ''),
  ('UX-CARD-21', 'A choice found while no emulator is open does not wait for the emulator. It is in the bottom card of the app\'s pages and in a notification at once, and Disko has it when the emulator is opened. Nothing is overwritten until the player has chosen.', '', ''),
 ]),
]),
]
