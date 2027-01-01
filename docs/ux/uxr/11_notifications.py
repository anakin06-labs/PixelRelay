# UXR chapter. Same form as 01_all.py.
CHAPTERS = [
('uxr-notifications', 'Notifications outside the app', [('when a card is made', 'when'), ('how a state reaches the player', 'reach')], [
 ('What the app shows outside itself', [
  ('UX-NOTE-01', 'Outside its own pages the app shows Disko over an open emulator, and notifications. Nothing else of it comes up over other apps.', 'PR-DISKO-2', ''),
  ('UX-NOTE-02', 'One silent line names the last save that moved.', 'PR-DISKO-2.1', ''),
  ('UX-NOTE-03', 'A save that needs a decision is a notification.', 'PR-DISKO-2.1', ''),
  ('UX-NOTE-04', 'An emulator that the app now syncs is told once, one time for each emulator.', 'PR-DISKO-2.1', ''),
  ('UX-NOTE-22', 'That Android gives the app no files is a notification: "File access is off", "Open PixelRelay to allow it". It goes once access is back.', 'PR-DISKO-2.1, PR-SYNC-5.2', ''),
  ('UX-NOTE-05', 'An emulator that needs the player (Unlock, Choose), and a save that does, are a notification where Disko may not appear over the emulator or is not shown (UX-SET-78). Where he is shown, an emulator that needs the player is said by him, by its card and by the bottom card.', 'PR-DISKO-2.2', ''),
  ('UX-NOTE-06', 'The notification says "Save uploaded" only when that save is on the server and is the newest one there.', 'PR-SYNC-5.1', ''),
  ('UX-NOTE-17', 'Every notification has one form: the app\'s small icon and the name "PixelRelay", then a title line and a text line.', 'PR-DISKO-2', ''),
 ], [('notifications', '1', 'The last save that moved: uploaded'), ('notifications', '2', 'The last save that moved: downloaded'), ('notifications', '3', 'A save that needs a decision'), ('notifications', '4', 'An emulator that now syncs')]),
 ('What a press does', [
  ('UX-NOTE-07', 'The notification for the last save that moved has the button "Pause". Pause stops everything, games too, until it is ended.', 'PR-SYNC-1.4', ''),
  ('UX-NOTE-08', 'While everything is paused that notification has the title "PixelRelay" and the text "Paused", and the button reads "Resume". "Resume" ends the pause. The bottom card has it too, on every page (UX-ALL-80).', 'PR-SYNC-1.4', ''),
  ('UX-NOTE-09', 'A press on a notification opens the page that settles it (UX-ALL-33): the game\'s page for a save, the emulator\'s page for an emulator, and the Access step of setup when file access is off.', '', ''),
  ('UX-NOTE-18', 'The notifications for a save that needs a decision, for an emulator that now syncs and for file access have no button. The press on the notification itself is the one thing to do.', '', ''),
 ], [('notifications', '5', 'Sync paused, with Resume')]),
 ('Words, and when a thing appears and goes', [
  ('UX-NOTE-10', 'The last save that moved: the title is the game\'s name, and the text is "Save uploaded", or "Newer save downloaded, from" and the device, as in "Newer save downloaded, from Nova". A save that needs a decision: the title is the game\'s name, and the text is what the matter is, "Two different saves". An emulator that now syncs: the title is the emulator\'s name, and the text is "Saves sync from now on".', '', ''),
  ('UX-NOTE-11', 'The line for the last save that moved is always there while the app runs. It changes when another save moves.', '', ''),
  ('UX-NOTE-12', 'The notification for a save that needs a decision is silent, as every notification is: the app makes no sound and does not vibrate. It goes when the check after the answer finds nothing left to ask.', '', ''),
  ('UX-NOTE-13', 'While Disko shows a save that needs a decision over the emulator, it is not a notification as well. It becomes one when the emulator is left and the matter is not answered.', '', ''),
  ('UX-NOTE-14', 'A server that cannot be reached is not a notification. It stands in the bottom card.', '', ''),
  ('UX-NOTE-21', 'A newer version of the app is not a notification. It stands in the bottom card on Home and in About.', 'PR-PROJECT-4.2', ''),
  ('UX-NOTE-16', 'With notifications not allowed, nothing is shown outside the app. The bottom card on Home carries what needs the player.', '', ''),
  ('UX-NOTE-19', 'For a save that is held back, the text of the notification is the line that names what looks wrong, as in "Blank save" (UX-GAME-31).', 'PR-SAFE-3', ''),
  ('UX-NOTE-20', 'Before any save has moved, the notification that is always there has the title "PixelRelay" and the text "No saves synced yet", with the button "Pause". When the first save moves, it names that save (UX-NOTE-10).', 'PR-DISKO-2', ''),
 ], [('notifications', '6', 'Before any save has moved')]),
]),
]
