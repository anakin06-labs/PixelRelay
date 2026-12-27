# Flow sheets for setup.
# SET = (title, [(key, title, section file, drawing number, [paths])])
# A press:    (ring text, which match, what the player does, what follows, key of the next sheet or None)
# A decision: ('?', 'Short question?', [(answer, what follows, key of the next sheet or None), ...])
NAME = 'setup'
SET = ('Setup', [
 ('s1', 'Welcome', 'setup', '1', [
  ('Start', 0, 'Presses Start', 'Access opens', 's2.1')]),
 ('s2.1', 'Access', 'setup', '2.1', [
  ('Allow', 0, 'Presses Allow on a row', 'Android\'s own screen opens. Back in the app the row has its tick and the highlight is on the next open row', None),
  ('?', 'Files and Background allowed?', [('yes', 'Next lights up', None), ('no', 'Next stays dim', None)]),
  ('Next', 0, 'Presses Next', 'The server step opens', 's3.1'),
  ('Back', 0, 'Presses Back', 'Welcome', 's1')]),
 ('s2.2', 'Access, on the nearly square screen', 'setup', '2.2', [
  ('Allow', 0, 'Presses Allow on a row', 'Android\'s own screen opens. Back in the app the row has its tick and the highlight is on the next open row', None),
  ('?', 'Files and Background allowed?', [('yes', 'Next lights up', None), ('no', 'Next stays dim', None)]),
  ('Next', 0, 'Presses Next', 'The server step opens', 's3.1'),
  ('Back', 0, 'Presses Back', 'Welcome', 's1')]),
 ('s3.1', 'Server: searching', 'setup', '3.1', [
  ('?', 'Server found on the network?', [('yes', 'It is shown on top, with Connect', 's3.2a'), ('several', 'Each has a row of its own with its own Connect, the newest first', 's3.11'), ('one with no account yet', 'Its row says "Make your account on the PC" and has no button', 's3.12'), ('not yet', 'The page stays as it is, still searching. The highlight is on "I HAVE A SERVER"', None), ('search ended, none found', 'The strip says "No server found" and the two cards stay', 's3.10')]),
  ('Type', 0, 'Presses Type', 'One field for the address stands in place of the two cards, the on-screen keyboard opens, and the main button is Connect', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The app fetches the helper', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.2a', 'Server: found', 'setup', '3.2a', [
  ('Connect', 0, 'Presses Connect', 'The app asks the server for a code and shows it', 's3.2b')]),
 ('s3.2b', 'Server: approve this code', 'setup', '3.2b', [
  ('Open', 0, 'Presses Open', 'The server\'s own page opens in the browser. The player approves the code there', None),
  ('?', 'Code approved?', [('yes', 'The row says Connected and Next lights up', 's3.2c'), ('refused, or run out', 'The row says "Code refused" or "Code expired" and its button is "Try again"', 's3.13')])]),
 ('s3.2c', 'Server: connected', 'setup', '3.2c', [
  ('Next', 0, 'Presses Next', 'Set up game library opens', 's4.1')]),
 ('s3.3', 'I need a server: the helper is fetched', 'setup', '3.3', [
  ('?', 'Helper fetched?', [('yes', 'The card says where it is, and the four steps appear', 's3.5'), ('no internet', 'The card says so, with Retry', 's3.4')]),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.4', 'I need a server: no internet', 'setup', '3.4', [
  ('Retry', 0, 'Presses Retry', 'The app tries to fetch the helper again', 's3.3'),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.5', 'I need a server: the four steps', 'setup', '3.5', [
  ('?', 'New server on the network?', [('yes', 'The waiting line says "Server found" and Continue lights up', 's3.6'), ('not yet', 'The page stays as it is. Continue stays dim', None)]),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.6', 'I need a server: server found', 'setup', '3.6', [
  ('Continue', 0, 'Presses Continue', 'The first server page, with the new server found', 's3.7'),
  ('?', 'Has the new server an account?', [('yes', 'Its row has Connect, with the highlight on it', 's3.7'), ('not yet', 'Its row says "Make your account on the PC" and has no button', 's3.12')])]),
 ('s3.7', 'Server: the new server is found', 'setup', '3.7', [
  ('Connect', 0, 'Presses Connect', 'The code is shown', 's3.2b')]),
 ('s3.8', 'Server: typing the address', 'setup', '3.8', [
  ('Connect', 0, 'Presses Connect', 'The app asks at that address', None),
  ('?', 'Server at that address?', [('yes', 'The app asks it for a code and shows it', 's3.2b'), ('nothing answers', '"Server not found" stands under the field', 's3.9')]),
  ('Back', 0, 'Presses Back', 'The keyboard closes and the two cards are back', 's3.1')]),
 ('s3.9', 'Server: nothing answers at the address', 'setup', '3.9', [
  ('Connect', 0, 'Presses Connect, with the address changed', 'The app asks at that address', None),
  ('?', 'Server at that address?', [('yes', 'The app asks it for a code and shows it', 's3.2b'), ('nothing answers', 'The page stays as it is', None)]),
  ('Back', 0, 'Presses Back', 'The keyboard closes and the two cards are back', 's3.1')]),
 ('s3.10', 'Server: no server found', 'setup', '3.10', [
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The app fetches the helper', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.11', 'Server: several servers found', 'setup', '3.11', [
  ('Connect', 0, 'Presses Connect, on the first row', 'The app asks that server for a code and shows it', 's3.2b'),
  ('Connect', 1, 'Presses Connect, on the second row', 'The app asks that server for a code and shows it', 's3.2b'),
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The app fetches the helper', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.12', 'Server: a new server with no account yet', 'setup', '3.12', [
  ('?', 'Account made on the PC?', [('yes', 'The row has Connect and the highlight moves to it', 's3.7'), ('not yet', 'The row says "Make your account on the PC" and has no button', None)]),
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The helper\'s page', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.13', 'Server: the code is refused', 'setup', '3.13', [
  ('Try again', 0, 'Presses Try again', 'The app asks the server for a new code and shows it, with Open as before', 's3.2b'),
  ('Back', 0, 'Presses Back', 'The first page of the step', 's3.1')]),
 ('s4.1', 'Set up game library: reading', 'setup', '4.1', [
  ('?', 'Games found?', [('yes', 'The page compares them with the server', 's4.4'), ('no folder', 'The folder row asks, with Choose', 's4.2'), ('a console not known', 'That folder asks, with Choose', 's4.3')])]),
 ('s4.2', 'Set up game library: no games found', 'setup', '4.2', [
  ('Choose', 0, 'Presses Choose', 'The folder browser opens. With a folder chosen, the page reads it', 's4.1'),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is compared and nothing is moved', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.3', 'Set up game library: a console is not known', 'setup', '4.3', [
  ('Choose', 0, 'Presses Choose', 'A list of consoles opens, and one press answers it', None),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Next', 0, 'Presses Next', 'The page goes on. Those games are left out until the console is chosen', 's4.4')]),
 ('s4.4', 'Set up game library: comparing', 'setup', '4.4', [
  ('?', 'Comparing done?', [('yes', 'The rows appear', 's4.5'), ('yes, and one side has nothing to move', 'That row says so and has no button', 's4.17'), ('server not reached', 'The strip says "Server not reached" and carries Retry. Next goes on without the comparison', 's4.13')])]),
 ('s4.5', 'Set up game library: where the games stand', 'setup', '4.5', [
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Choose', 0, 'Presses Choose, on Upload', 'The games missing on the server, by system', 's4.6'),
  ('Choose', 1, 'Presses Choose, on Download', 'The games on the server only, by system', 's4.7'),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is moved', 's5')]),
 ('s4.6', 'Set up game library: upload, by system', 'setup', '4.6', [
  ('Nintendo DS', 0, 'Presses A on a system', 'Its tick is set or taken away. The strip adds up what is ticked', None),
  ('Done', 0, 'Presses Done', 'Back at the rows. Upload says what was chosen', 's4.8'),
  ('?', 'Anything ticked on either list?', [('yes', 'At the rows the main button is Move games', 's4.8'), ('no', 'At the rows the main button is Next again', 's4.5')]),
  ('Back', 0, 'Presses Back', 'Back at the rows. What was changed on this visit is dropped', None)]),
 ('s4.7', 'Set up game library: download, by system', 'setup', '4.7', [
  ('Game Boy Advance', 0, 'Presses A on a system', 'Its tick is set or taken away. The strip adds up what is ticked, against the free space', None),
  ('?', 'Room for what is ticked?', [('yes', 'Done can be pressed', None), ('no', 'The strip says "Not enough room" and Done is dim', 's4.14')]),
  ('Done', 0, 'Presses Done', 'Back at the rows. Download says what was chosen', 's4.8'),
  ('?', 'Anything ticked on either list?', [('yes', 'At the rows the main button is Move games', 's4.8'), ('no', 'At the rows the main button is Next again', 's4.5')]),
  ('Back', 0, 'Presses Back', 'Back at the rows. What was changed on this visit is dropped', None)]),
 ('s4.8', 'Set up game library: what was chosen', 'setup', '4.8', [
  ('Change', 1, 'Presses Change, on Upload', 'The upload list, as it was left. To go on without moving, the player takes the ticks away there', 's4.6'),
  ('Change', 2, 'Presses Change, on Download', 'The download list, as it was left. To go on without moving, the player takes the ticks away there', 's4.7'),
  ('Move games', 0, 'Presses Move games', 'The app writes one package and opens the helper\'s page', 's4.9')]),
 ('s4.9', 'Set up game library: the helper\'s page', 'setup', '4.9', [
  ('?', 'USB debugging on?', [('yes', 'Step 1 has no line under it', None), ('no', 'Step 1 says "USB debugging is off", with Open', None)]),
  ('Open', 0, 'Presses Open', 'Android\'s developer options open, at the line "USB debugging". When it is on, the line and the button go away by themselves', None),
  ('?', 'Helper copying?', [('yes', 'The strip counts the games as they arrive', 's4.10'), ('not yet', 'The strip says "Waiting for the helper"', None)]),
  ('Back', 0, 'Presses Back', 'Back at the rows, with what was chosen', 's4.8')]),
 ('s4.10', 'Set up game library: games arriving', 'setup', '4.10', [
  ('?', 'Every game arrived?', [('yes', 'The strip says Done and Continue lights up', 's4.11'), ('cable pulled, or helper stopped', 'The strip says "Stopped" with how many arrived, and the main button is Continue', 's4.15')])]),
 ('s4.11', 'Set up game library: done', 'setup', '4.11', [
  ('Continue', 0, 'Presses Continue', 'Back at the rows, every one ticked', 's4.12')]),
 ('s4.12', 'Set up game library: everything in order', 'setup', '4.12', [
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Next', 0, 'Presses Next', 'Appearance', 's5')]),
 ('s4.13', 'Set up game library: server not reached', 'setup', '4.13', [
  ('Retry', 0, 'Presses Retry', 'The page compares again', 's4.4'),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is compared and nothing is moved', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.14', 'Set up game library: not enough room', 'setup', '4.14', [
  ('PlayStation 2', 0, 'Presses A on a ticked system', 'Its tick is taken away. When the rest fits, the strip says the count and size again and Done is lit', 's4.7'),
  ('Back', 0, 'Presses Back', 'Back at the rows. What was changed on this visit is dropped', None)]),
 ('s4.15', 'Set up game library: the helper stopped early', 'setup', '4.15', [
  ('Continue', 0, 'Presses Continue', 'Back at the rows, with the new numbers', 's4.16'),
  ('Back', 0, 'Presses Back', 'Back at the rows, with the new numbers', 's4.16')]),
 ('s4.16', 'Set up game library: the rows after a stop', 'setup', '4.16', [
  ('Change', 1, 'Presses Change, on Upload', 'The upload list, with what is still ticked', 's4.6'),
  ('Change', 2, 'Presses Change, on Download', 'The download list, with what is still ticked', 's4.7'),
  ('Move games', 0, 'Presses Move games', 'The app writes one package with what is left and opens the helper\'s page', 's4.9')]),
 ('s4.17', 'Set up game library: one side has nothing to move', 'setup', '4.17', [
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Choose', 0, 'Presses Choose, on Download', 'The games on the server only, by system', 's4.7'),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is moved', 's5')]),
 ('s4.18', 'Set up game library, opened from Settings', 'setup', '4.18', [
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads and compares again', None),
  ('Choose', 0, 'Presses Choose, on Upload', 'The games missing on the server, by system, as in setup', 's4.6'),
  ('Choose', 1, 'Presses Choose, on Download', 'The games on the server only, by system, as in setup', 's4.7'),
  ('Back', 0, 'Presses Back', 'Settings, at "Games"', None)]),
 ('s5', 'Appearance', 'setup', '5', [
  ('Next', 0, 'Presses Next', 'Your saves. What was picked is kept. With nothing picked the look stays as it is', 's6.1'),
  ('Back', 0, 'Presses Back', 'Set up game library, as it was left', 's4.12')]),
 ('s6.1', 'Your saves', 'setup', '6.1', [
  ('?', 'Any emulator found?', [('yes', 'They stand as cards, and the main button is Sync', None), ('no', 'The strip says "No emulators found" and the main button is Done', 's6.7')]),
  ('Sync', 0, 'Presses Sync', 'The app looks through each emulator and shows it as it goes', 's6.2'),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.2', 'Your saves: syncing', 'setup', '6.2', [
  ('?', 'Any emulator locked?', [('no', 'Every emulator has its mark. The button is Done', 's6.4'), ('yes', 'They carry the lock. Unlock is offered once, for all of them', 's6.3'), ('a save needs a decision', 'Its emulator\'s card carries the red mark. The button is Done', 's6.8'), ('server not reached', 'The strip says "Server not reached" and the main button is "Sync", as when the page opened', 's6.5')]),
  ('?', 'An emulator with no save yet?', [('yes', 'Its card carries the gray mark', 's6.6'), ('no', 'Its card has its tick', None)])]),
 ('s6.3', 'Your saves: some are locked', 'setup', '6.3', [
  ('Unlock', 0, 'Presses Unlock', 'The Unlock page', 'sU'),
  ('Done', 0, 'Presses Done', 'Home. The locked emulators stay locked, and Home says so', None)]),
 ('s6.4', 'Your saves: done', 'setup', '6.4', [
  ('Done', 0, 'Presses Done', 'Home', None)]),
 ('s6.5', 'Your saves: server not reached', 'setup', '6.5', [
  ('Sync', 0, 'Presses Sync', 'The app carries on with the emulators not done yet', 's6.2'),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.6', 'Your saves: an emulator with no save yet', 'setup', '6.6', [
  ('Done', 0, 'Presses Done', 'Home. The emulator with the gray mark waits for its first save', None)]),
 ('s6.7', 'Your saves: no emulator found', 'setup', '6.7', [
  ('Done', 0, 'Presses Done', 'Home, which says "No emulators found"', None),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.8', 'Your saves: a save needs a decision', 'setup', '6.8', [
  ('Done', 0, 'Presses Done', 'Home. Its bottom card shows the game and "Two different saves", with the two saves to press', None),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('sU', 'The Unlock page', 'setup', 'Ua', [
  ('Open', 0, 'Presses Open, on Wireless debugging', 'Android\'s own page for Wireless debugging opens. Back in the app the row has its tick', None),
  ('Allow', 0, 'Presses Allow, on Notifications', 'Android asks for the permission to show notifications', None),
  ('Open', 1, 'Presses Open, on row 4', 'Android\'s Wireless debugging page opens again. "Pair device with pairing code" is tapped there, and the code is typed into the PixelRelay notification', None),
  ('?', 'Every step done?', [('yes', 'Every row has its tick and the main button Done stands beside Back', 'sUb'), ('not yet', 'Each row ticks by itself as Android reports it', None), ('no Wi-Fi', 'Row 2 says "Turn Wi-Fi on" and has no button until it is on', 'sUc')]),
  ('Back', 0, 'Presses Back', 'Your saves, as it was', 's6.3')]),
 ('sUb', 'The Unlock page: every row ticked', 'setup', 'Ub', [
  ('Done', 0, 'Presses Done', 'Back to where it was opened from. Your saves shows the unlocked emulators being looked at, then their marks', 's6.2'),
  ('Back', 0, 'Presses Back', 'The same as Done', 's6.2')]),
 ('sUc', 'The Unlock page: no Wi-Fi', 'setup', 'Uc', [
  ('?', 'Wi-Fi on?', [('yes', 'Row 2 says "Needs Wi-Fi" and has Open again', 'sU'), ('not yet', 'Row 2 says "Turn Wi-Fi on" and has no button', None)]),
  ('Allow', 0, 'Presses Allow, on Notifications', 'Android asks for the permission to show notifications', None),
  ('Back', 0, 'Presses Back', 'Your saves, as it was', 's6.3')]),
 ('sUd', 'The Unlock page: what Unlock is used for', 'setup', 'Ud', [
  ('Open', 0, 'Presses Open, on Wireless debugging', 'Android\'s own page for Wireless debugging opens. Nothing in the strip under the rows can be pressed', None),
  ('Back', 0, 'Presses Back', 'Your saves, as it was', 's6.3')]),
])
