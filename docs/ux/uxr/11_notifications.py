# UXR chapter. Same form as 01_all.py.
CHAPTERS = [
('uxr-notifications', 'Notifications outside the app', [('when a card is made', 'when'), ('how a state reaches the player', 'reach')], [
 ('What the app shows outside itself', [
  ('UX-NOTE-01', 'Outside an emulator and outside its own pages, the app shows notifications and nothing else. It puts nothing over other apps except Disko over an emulator.', 'PR-DISKO-2', ''),
  ('UX-NOTE-02', 'One silent line names the last save that moved.', 'PR-DISKO-2.1', ''),
  ('UX-NOTE-03', 'A save that needs a decision is a notification.', 'PR-DISKO-2.1', ''),
  ('UX-NOTE-04', 'An emulator that the app now syncs is told once, one time for each emulator.', 'PR-DISKO-2.1', ''),
  ('UX-NOTE-05', 'Where Disko may not appear over an emulator, or is turned off in Settings, what needs the player is a notification.', 'PR-DISKO-2.2', ''),
  ('UX-NOTE-06', 'The notification says "Save uploaded" only when that save is on the server and is the newest one there.', 'PR-SYNC-5.1', ''),
  ('UX-NOTE-17', 'Every notification has one form: the app\'s small icon and the name "PixelRelay", then a title line and a text line.', 'PR-DISKO-2', ''),
 ], [('notifications', '1', 'The last save that moved: uploaded'), ('notifications', '2', 'The last save that moved: downloaded'), ('notifications', '3', 'A save that needs a decision'), ('notifications', '4', 'An emulator that now syncs')]),
 ('What a press does', [
  ('UX-NOTE-07', 'The notification for the last save that moved has the button "Pause". Pause stops everything, games too, until it is ended.', 'PR-SYNC-1.4', ''),
  ('UX-NOTE-08', 'While everything is paused that notification has the title "PixelRelay" and the text "Paused", and the button reads "Resume". "Resume" ends the pause.', 'PR-SYNC-1.4', ''),
  ('UX-NOTE-09', 'A press on a notification opens the page that settles it (UX-ALL-33): the game\'s page for a save, the emulator\'s page for an emulator.', '', ''),
  ('UX-NOTE-18', 'The notifications for a save that needs a decision and for an emulator that now syncs have no button. The press on the notification itself is the one thing to do.', '', ''),
 ], [('notifications', '5', 'Sync paused, with Resume')]),
 ('Words, and when a thing appears and goes', [
  ('UX-NOTE-10', 'The last save that moved: the title is the game\'s name, and the text is "Save uploaded", or "Newer save downloaded, from" and the device, as in "Newer save downloaded, from Nova". A save that needs a decision: the title is the game\'s name, and the text is what the matter is, "Two different saves". An emulator that now syncs: the title is the emulator\'s name, and the text is "Saves sync from now on".', '', ''),
  ('UX-NOTE-11', 'The line for the last save that moved is always there while the app runs. It changes when another save moves.', '', ''),
  ('UX-NOTE-12', 'The notification for a save that needs a decision is silent, as every notification is: the app makes no sound and does not vibrate. It goes when the check after the answer finds nothing left to ask.', '', ''),
  ('UX-NOTE-13', 'While Disko shows a save that needs a decision over the emulator, it is not a notification as well. It becomes one when the emulator is left and the matter is not answered.', '', ''),
  ('UX-NOTE-14', 'An emulator that needs the player (Unlock, Choose) and a server that cannot be reached are not notifications. They stand in the app, on the emulator\'s card and in the bottom card. An emulator that needs the player is a notification only where Disko cannot show it (UX-NOTE-05).', '', ''),
  ('UX-NOTE-15', 'Disko turned off in Settings (UX-SET-14) counts as Disko not being able to appear. What needs the player is then a notification (UX-NOTE-05).', 'PR-DISKO-2.2', ''),
  ('UX-NOTE-16', 'With notifications not allowed, nothing is shown outside the app. The bottom card on Home carries what needs the player.', '', ''),
  ('UX-NOTE-19', 'For a save that is held back, the text of the notification is the line that names what looks wrong, as in "Blank save" (UX-GAME-31).', 'PR-SAFE-3', ''),
  ('UX-NOTE-20', 'Before any save has moved, the notification that is always there has the title "PixelRelay" and the text "No saves synced yet", with the button "Pause". When the first save moves, it names that save (UX-NOTE-10).', 'PR-DISKO-2', ''),
 ], [('notifications', '6', 'Before any save has moved')]),
]),
]
