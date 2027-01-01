# UXR chapter. Same form as 01_all.py.
CHAPTERS = [
('uxr-unlock', 'The Unlock page', [('Setup', 'setup'), ('the controller', 'controller')], [
 ('What is on it', [
  ('UX-UNL-01', 'The Unlock page has the same two columns as a setup step (UX-SUP-07, UX-SUP-08). The heading is "UNLOCK" and the line under it is "Done once, for every emulator".', 'PR-SETUP-2.1', ''),
  ('UX-UNL-02', 'On the right are four numbered rows, one for each step, in the order they are done.', 'PR-SETUP-2', ''),
  ('UX-UNL-03', 'Row 1: "Enable Developer options". Each row is named for what is to be done.', '', ''),
  ('UX-UNL-04', 'Row 2: "Allow notifications", "To type the pairing code", with the button "Allow".', '', ''),
  ('UX-UNL-05', 'Row 3: "Enable Wireless debugging", "Needs Wi-Fi", with the button "Open".', '', ''),
  ('UX-UNL-07', 'Row 4: "Enter the pairing code", with the button "Open" once rows 1 to 3 are ticked, and with the line: Tap Wireless debugging, then "Pair device with pairing code", and type the code in the PixelRelay notification. After a code that was not the one Android showed, "Wrong code · Try again" stands there in red in place of that line, and after a code that was typed when Android showed none any more, "Open the pairing code, then try again".', 'PR-SETUP-2.1', ''),
  ('UX-UNL-08', 'The page has no step counter. Bottom right stands Back, with the letter B, and no main button. Once every row is ticked "Done" stands there alone (UX-UNL-14).', 'PR-SCREEN-7.2', ''),
 ], [('setup', 'Ua', 'The Unlock page'), ('setup', 'Ue', 'After a wrong code')]),
 ('The states of a row', [
  ('UX-UNL-09', 'A row that is still to do shows its number.', '', ''),
  ('UX-UNL-10', 'A row ticks itself as Android reports it: a tick stands in place of its number, and its button is gone.', 'PR-SCREEN-2', ''),
  ('UX-UNL-11', 'The highlight is on the step to do next.', 'PR-SCREEN-7', ''),
  ('UX-UNL-12', 'While Developer options are off, row 1 says under its name: Tap "Build number" 7 times. Its button is "Open", which opens Android\'s own page about the handheld, where the build number stands.', '', ''),
  ('UX-UNL-13', 'Row 4 is the pairing, whole. "Open" opens Android\'s own page for Wireless debugging, and PixelRelay waits for the code. The row keeps its button until the code was taken, so that page can always be opened again, and ticks by itself.', 'PR-SCREEN-7', ''),
  ('UX-UNL-14', 'When all four rows are ticked, "Done" is the one button at the foot, lit, with the highlight on it. Back is gone. A on it goes back to the page Unlock was opened from, and B does what "Done" does.', 'PR-SCREEN-2.6', ''),
  ('UX-UNL-29', 'A ticked row keeps its name. The words under the name are gone with its button.', 'PR-SCREEN-2', ''),
 ], [('setup', 'Ub', 'Every row ticked, with Done')]),
 ('What a press does', [
  ('UX-UNL-15', 'A on "Open" in row 3: opens Android\'s own page for Wireless debugging. With notifications allowed PixelRelay waits for the code from then on, so that whoever goes straight on to the code can type it.', '', ''),
  ('UX-UNL-16', 'A on "Allow" in row 2: Android asks for the permission to show notifications.', '', ''),
  ('UX-UNL-17', 'The pairing code is typed in the PixelRelay notification, not on this page. After a wrong code the notification says "Wrong code · Try again", and it comes up again by itself with its field, at once and when Android shows its next code.', 'PR-SETUP-2.1', ''),
  ('UX-UNL-18', 'B: back to the page Unlock was opened from.', 'PR-SCREEN-7', ''),
  ('UX-UNL-19', 'Coming back from Android\'s pages, the page is as it was left, with the rows that are done ticked (UX-ALL-23).', 'PR-SCREEN-7.3', ''),
  ('UX-UNL-20', 'When the handheld has no Wi-Fi, row 3 says "Turn Wi-Fi on" and has no button until Wi-Fi is on.', '', ''),
  ('UX-UNL-30', 'While row 3 waits for Wi-Fi, and nothing else is to do, the highlight is on Back.', 'PR-SCREEN-7', ''),
 ], [('setup', 'Uc', 'No Wi-Fi: row 3 has no button')]),
 ('What Disko says', [
  ('UX-UNL-21', 'With the page open and Unlock not done, Disko says "It\'s locked. I can\'t see its saves."', 'PR-DISKO-3', ''),
  ('UX-UNL-22', 'Disko keeps the line of UX-UNL-21 for every row. When all four rows are ticked he says "Unlocked."', 'PR-DISKO-3', ''),
 ]),
 ('Where it opens from, and what it hands on', [
  ('UX-UNL-23', 'The page opens from "Unlock" in the strip of Your saves (UX-SSAV-17), from "Unlock" on the bottom card (UX-HOME-20) and at Disko (UX-DEMU-41), from "Access" in an emulator\'s settings (UX-ESET-10), and while app storage is locked, from "App storage" in Settings (UX-SET-12).', 'PR-SETUP-2', ''),
  ('UX-UNL-24', 'Unlock is done once. It opens every emulator that keeps its saves in its own app storage, all together.', 'PR-SETUP-2.1', ''),
  ('UX-UNL-25', 'Unlock can be passed over. The emulators that wait for it stay named where it is offered.', 'PR-SETUP-1', ''),
  ('UX-UNL-26', 'A row\'s words stand under its name. Under the four rows, in full on both screens, stands a strip headed "Unlock is used for". It names everything the app uses Unlock for: "Reading and writing the emulators\' saves", "Seeing which emulator runs, and restarting it", "Keeping PixelRelay running once closed". Nothing in it can be pressed, and the highlight never stands on it.', 'PR-SETUP-2.3', ''),
  ('UX-UNL-31', 'The strip is the last thing on the page. Where the rows fill the screen, the page scrolls down to it (UX-ALL-06).', '', ''),
 ], [('setup', 'Ud', 'What Unlock is used for')]),
 ('What is not on it', [
  ('UX-UNL-27', 'The page lists no emulator. Which emulators are locked is shown by their cards where Unlock is offered.', 'PR-SETUP-2', ''),
  ('UX-UNL-32', 'When Unlock was taken away in Android\'s settings, the page shows row 4 with its number and its button again, and Disko says the line of UX-UNL-21. Unlock is offered again everywhere it is offered before it was ever done (UX-UNL-23). The same holds when the handheld is on Wi-Fi and no connection has opened for some minutes; it goes by itself once one opens.', 'PR-SETUP-2.4, PR-SETUP-2.5', ''),
  ('UX-UNL-28', 'The page shows no time (UX-SUP-24), and nothing floats over it (UX-SUP-14).', 'PR-SCREEN-2.7', ''),
 ]),
]),
]
