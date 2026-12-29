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
  ('Set up', 0, 'Presses Set up', 'The app fetches PixelRelay Helper', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.2a', 'Server: found', 'setup', '3.2a', [
  ('Connect', 0, 'Presses Connect', 'The app asks the server for a code and shows it', 's3.2b')]),
 ('s3.2b', 'Server: approve this code', 'setup', '3.2b', [
  ('Open', 0, 'Presses Open', 'The server\'s own page opens in the browser. The player approves the code there', None),
  ('?', 'Code approved?', [('yes', 'The row says Connected and Next lights up', 's3.2c'), ('refused, or run out', 'The row says "Code refused" or "Code expired" and its button is "Try again"', 's3.13')])]),
 ('s3.2c', 'Server: connected', 'setup', '3.2c', [
  ('Next', 0, 'Presses Next', 'Set up game library opens', 's4.1')]),
 ('s3.3', 'I need a server: PixelRelay Helper is fetched', 'setup', '3.3', [
  ('?', 'Helper fetched?', [('yes', 'The card says where it is, and the four steps appear', 's3.5'), ('no internet, and one fetched earlier is there', 'The card says where it is, and the four steps appear', 's3.5'), ('no internet', 'The card says so, with Retry', 's3.4'), ('another reason', 'The card says it in the same place, with Retry', 's3.4')]),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.4', 'I need a server: no internet', 'setup', '3.4', [
  ('Retry', 0, 'Presses Retry', 'The app tries to fetch the helper again', 's3.3'),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.5', 'I need a server: the four steps', 'setup', '3.5', [
  ('?', 'New server on the network?', [('yes', 'The strip says "Server found" and Continue lights up', 's3.6'), ('yes, with no account yet', 'The strip says "Account required"', 's3.16'), ('not yet', 'The page stays as it is. Continue stays dim', None)]),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.16', 'I need a server: a server with no account yet', 'setup', '3.16', [
  ('?', 'Account made on the PC?', [('yes', 'The strip says "Server found" and Continue lights up', 's3.6'), ('not yet', 'The page stays as it is. Continue stays dim', None)]),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.6', 'I need a server: server found', 'setup', '3.6', [
  ('Continue', 0, 'Presses Continue', 'The first server page, with the new server found', 's3.7'),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.7')]),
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
  ('Set up', 0, 'Presses Set up', 'The app fetches PixelRelay Helper', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.11', 'Server: several servers found', 'setup', '3.11', [
  ('Connect', 0, 'Presses Connect, on the first row', 'The app asks that server for a code and shows it', 's3.2b'),
  ('Connect', 1, 'Presses Connect, on the second row', 'The app asks that server for a code and shows it', 's3.2b'),
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The app fetches PixelRelay Helper', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.12', 'Server: a new server with no account yet', 'setup', '3.12', [
  ('?', 'Account made on the PC?', [('yes', 'The row has Connect and the highlight moves to it', 's3.7'), ('not yet', 'The row says "Make your account on the PC" and has no button', None)]),
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The page with PixelRelay Helper', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.13', 'Server: the code is refused', 'setup', '3.13', [
  ('Try again', 0, 'Presses Try again', 'The app asks the server for a new code and shows it, with Open as before', 's3.2b'),
  ('Back', 0, 'Presses Back', 'The first page of the step', 's3.1')]),
 ('s4.1', 'Set up game library: reading', 'setup', '4.1', [
  ('?', 'Games folder found?', [('yes', 'The page compares the games with the server', 's4.3'), ('no', 'The page looks at the server alone, then offers Create', 's4.10'), ('a console not known', 'That folder asks, with Choose', 's4.2')])]),
 ('s4.2', 'Set up game library: a console is not known', 'setup', '4.2', [
  ('Choose', 0, 'Presses Choose', 'A list of consoles opens, and one press answers it', None),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Next', 0, 'Presses Next', 'The page goes on. Those games are left out until the console is chosen', 's4.3')]),
 ('s4.3', 'Set up game library: comparing', 'setup', '4.3', [
  ('?', 'Comparing done?', [('yes', 'The consoles on the server stand as tiles, and under them the consoles missing on the server', 's4.5'), ('yes, and the server has no games', 'The place of the tiles says "No games on your server yet", and the highlight is on Use helper', 's4.11'), ('yes, and every game is in both places', 'Every tile has its green tick, "Missing on server" says "None", Use helper is dim, and the highlight is on Next', 's4.18'), ('server not reached', 'The strip says "Server not reached" and carries Retry. Next goes on without the comparison', 's4.4')])]),
 ('s4.4', 'Set up game library: server not reached', 'setup', '4.4', [
  ('Retry', 0, 'Presses Retry', 'The page compares again', 's4.3'),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is compared and nothing is downloaded', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c'),
  ('?', 'Does the server answer again?', [('yes', 'The page compares by itself', 's4.3'), ('not yet', 'The strip goes on saying "Server not reached"', None)])]),
 ('s4.5', 'Set up game library: the consoles', 'setup', '4.5', [
  ('Game Boy Advance', 0, 'Presses A on a console under On your server', 'Its tile is ticked. The bar grows by it, and the main button is Download', 's4.6'),
  ('Sega Saturn', 0, 'Presses A on a console that says "No emulator"', 'Nothing happens. It cannot be ticked', None),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Game Boy Advance', 1, 'Presses A on a console under Missing on server', 'That console\'s games that the server lacks, by name. Nothing is ticked there', 's4.12'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Which way games go is chosen on the PC', 's4.14'),
  ('?', 'Highlight on Use helper?', [('yes', 'Disko says "My helper copies games from your PC." Nothing else on the page changes', 's4.13'), ('no', 'Disko says "Pick what you want here."', None)]),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is downloaded and nothing is moved', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.6', 'Set up game library: consoles ticked', 'setup', '4.6', [
  ('Nintendo DS', 0, 'Presses A on a ticked console', 'Its tick is taken away. With nothing ticked the main button is Next again', None),
  ('PlayStation', 0, 'Presses A on another console', 'It is ticked too, and the bar grows by it', None),
  ('?', 'Room for what is ticked?', [('yes', 'Download is lit', None), ('no', 'The bar runs over in red, the room says "Not enough room", and Download is dim', 's4.7')]),
  ('Download', 0, 'Presses Download', 'The games of the ticked consoles are fetched in the app, over the network. Each tile fills as its games arrive', 's4.8'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Which way games go is chosen on the PC', 's4.14'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.7', 'Set up game library: not enough room', 'setup', '4.7', [
  ('PlayStation 2', 0, 'Presses A on a ticked console', 'Its tick is taken away. When the rest fits, the room is stated again and Download is lit', 's4.6'),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.8', 'Set up game library: downloading', 'setup', '4.8', [
  ('Game Boy Advance', 0, 'Presses A on a console that is downloading', 'It is unticked and its downloads stop. The other consoles go on', None),
  ('?', 'Every game of a console arrived?', [('yes', 'Its tile turns green, with its tick, and cannot be pressed', 's4.9'), ('not yet', 'The tile says how many have arrived, as in "88 of 212", and fills', None)]),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Which way games go is chosen on the PC', 's4.14'),
  ('Next', 0, 'Presses Next', 'Appearance. The downloads go on', 's5'),
  ('Back', 0, 'Presses Back', 'The server step. The downloads go on', 's3.2c')]),
 ('s4.9', 'Set up game library: a console has arrived', 'setup', '4.9', [
  ('Game Boy Advance', 0, 'Presses A on the green tile', 'Nothing happens. It cannot be pressed', None),
  ('Nintendo DS', 0, 'Presses A on the console that is still downloading', 'It is unticked and its downloads stop', None),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Which way games go is chosen on the PC', 's4.14'),
  ('Next', 0, 'Presses Next', 'Appearance. The downloads go on', 's5'),
  ('Back', 0, 'Presses Back', 'The server step. The downloads go on', 's3.2c')]),
 ('s4.10', 'Set up game library: no games folder', 'setup', '4.10', [
  ('Create', 0, 'Presses Create', 'A folder named ROMs is made on the SD card, or on internal storage when there is no card. The page says where the games go and the room there, and the tiles can be ticked', 's4.5'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens', 's4.14'),
  ('Next', 0, 'Presses Next', 'Appearance. No folder is made and nothing is downloaded', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.11', 'Set up game library: a server with no games', 'setup', '4.11', [
  ('?', 'Has this handheld games to bring?', [('no', 'The group "Missing on server" is not shown', None), ('yes', 'The group stands as always', None)]),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Games on the PC are chosen there', 's4.14'),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is copied', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.12', 'Set up game library: the games of a console missing on the server', 'setup', '4.12', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Which way games go is chosen on the PC', 's4.14'),
  ('Back', 0, 'Presses Back', 'Back at the page', 's4.5')]),
 ('s4.13', 'Set up game library: the highlight on Use helper', 'setup', '4.13', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Which way games go is chosen on the PC', 's4.14'),
  ('Download', 0, 'Presses Download', 'The games of the ticked consoles are fetched in the app, over the network, and the helper is not needed for them', 's4.8'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.14', 'Set up game library: the helper\'s page', 'setup', '4.14', [
  ('?', 'Does the helper see this handheld?', [('yes', 'Steps 1 and 2 get a tick, and the strip says "Helper connected"', 's4.24'), ('it works with another handheld', 'The strip says "Helper in use"', 's4.27'), ('not yet', 'The strip says "Waiting for helper". Nothing has to be typed or pressed here', None), ('open on another PC, or Windows was told no', 'The strip goes on saying "Waiting for helper". A cable works all the same', None)]),
  ('?', 'Is the helper opened on the PC?', [('yes', 'It asks from where and to where', 'hw19'), ('not yet', 'The page stays as it is', None)]),
  ('?', 'Has the server more games now?', [('yes', 'The strip says how many it has, with a tick', 's4.25'), ('not yet', 'The app asks the server to look through its library every two minutes', None)]),
  ('Continue', 0, 'Presses Continue', 'Back at the page, which reads and compares again', 's4.5'),
  ('Back', 0, 'Presses Back', 'The same as Continue', 's4.5')]),
 ('s4.24', 'Set up game library: the helper sees this handheld', 'setup', '4.24', [
  ('?', 'Copy games pressed for this handheld?', [('yes', 'Step 3 gets its tick, and the strip counts the games as they arrive', 's4.15'), ('not yet', 'The page stays as it is', None)]),
  ('?', 'Is the helper still there?', [('yes', 'The page stays as it is', None), ('no', 'The strip says "Waiting for helper" again', 's4.14')]),
  ('Continue', 0, 'Presses Continue', 'Back at the page, which reads and compares again', 's4.5'),
  ('Back', 0, 'Presses Back', 'The same as Continue', 's4.5')]),
 ('s4.27', 'Set up game library: the helper works with another handheld', 'setup', '4.27', [
  ('?', 'Is the helper free?', [('yes', 'The strip says "Helper connected"', 's4.24'), ('not yet', 'The page stays as it is', None)]),
  ('Continue', 0, 'Presses Continue', 'Back at the page, which reads and compares again', 's4.5'),
  ('Back', 0, 'Presses Back', 'The same as Continue', 's4.5')]),
 ('s4.15', 'Set up game library: games are being copied', 'setup', '4.15', [
  ('?', 'Every game arrived?', [('yes', 'The strip says "Complete" with how many', 's4.16'), ('all but some', 'The strip says how many failed. The reasons stand in the helper', 's4.26'), ('Stop pressed, or the helper closed', 'The strip says "Stopped" with how many arrived', 's4.17'), ('Wi-Fi lost, or the handheld asleep', 'The same. The games that arrived whole are kept', 's4.17')]),
  ('Continue', 0, 'Presses Continue', 'Back at the page, which reads and compares again', 's4.5'),
  ('Back', 0, 'Presses Back', 'The same as Continue. The games go on moving, also when the player goes on with setup', 's4.5')]),
 ('s4.16', 'Set up game library: every game has arrived', 'setup', '4.16', [
  ('?', 'Copy games pressed again on the PC?', [('yes', 'The strip counts the games of the new run', 's4.15'), ('no', 'The strip keeps the result', None)]),
  ('Continue', 0, 'Presses Continue', 'Back at the page, which reads and compares again', 's4.5'),
  ('Back', 0, 'Presses Back', 'The same as Continue', 's4.5')]),
 ('s4.26', 'Set up game library: some games were not copied', 'setup', '4.26', [
  ('?', 'Copy games pressed again on the PC?', [('yes', 'The strip counts the games of the new run', 's4.15'), ('no', 'The strip keeps the result', None)]),
  ('Continue', 0, 'Presses Continue', 'Back at the page, which reads and compares again', 's4.5'),
  ('Back', 0, 'Presses Back', 'The same as Continue', 's4.5')]),
 ('s4.17', 'Set up game library: the copying stopped early', 'setup', '4.17', [
  ('?', 'Copy games pressed again on the PC?', [('yes', 'It goes on with what is left', 's4.15'), ('no', 'The strip keeps the result', None)]),
  ('Continue', 0, 'Presses Continue', 'Back at the page, which reads and compares again', 's4.5'),
  ('Back', 0, 'Presses Back', 'The same as Continue', 's4.5')]),
 ('s4.25', 'Set up game library: the server has more games', 'setup', '4.25', [
  ('?', 'Has the server still more games?', [('yes', 'The number grows', None), ('no', 'The page stays as it is', None)]),
  ('Continue', 0, 'Presses Continue', 'Back at the page, which reads and compares again', 's4.5'),
  ('Back', 0, 'Presses Back', 'The same as Continue', 's4.5')]),
 ('s4.18', 'Set up game library: everything in place', 'setup', '4.18', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens, for more games from the PC', 's4.14'),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Next', 0, 'Presses Next', 'Appearance', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.19', 'Set up game library, opened from Settings', 'setup', '4.19', [
  ('Nintendo DS', 0, 'Presses A on a console under On your server', 'Its tile is ticked, and Download stands where Next is in setup', 's4.6'),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads and compares again', None),
  ('PlayStation', 1, 'Presses A on the console under Missing on server', 'That console\'s games that the server lacks, by name. Nothing is ticked there', 's4.12'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Which way games go is chosen on the PC', 's4.14'),
  ('Back', 0, 'Presses Back', 'Settings, at "Games"', None)]),
 ('s5', 'Appearance', 'setup', '5', [
  ('Next', 0, 'Presses Next', 'Your saves. What was picked is kept. With nothing picked the look stays as it is', 's6.1'),
  ('Back', 0, 'Presses Back', 'Set up game library, as it was left', 's4.5')]),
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
  ('Sync', 0, 'Presses Sync', 'The app tries again', 's6.2'),
  ('Back', 0, 'Presses Back', 'Appearance', 's5'),
  ('?', 'Does the server answer again?', [('yes, and a look got through', 'The step has its result by itself', 's6.4'), ('not yet', 'The page stays as it is', None)]),
  ('?', 'Did a sync go through here before?', [('yes, and the step was opened again', 'The page says the same, but the main button is "Done". Setup ends and Home opens', None), ('no', 'The main button is "Sync"', None)])]),
 ('s6.6', 'Your saves: an emulator with no save yet', 'setup', '6.6', [
  ('Done', 0, 'Presses Done', 'Home. The emulator with the gray mark waits for its first save', None)]),
 ('s6.7', 'Your saves: no emulator found', 'setup', '6.7', [
  ('Done', 0, 'Presses Done', 'Home, which says "No emulators found"', None),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.8', 'Your saves: a save needs a decision', 'setup', '6.8', [
  ('Done', 0, 'Presses Done', 'Home. Its bottom card shows the game and "Two different saves", with the two saves to press', None),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('sU', 'The Unlock page', 'setup', 'Ua', [
  ('Open', 0, 'Presses Open, on Enter the pairing code', 'Android\'s own page opens and PixelRelay waits for the code. Wireless debugging is tapped there, then "Pair device with pairing code", and the code is typed into the PixelRelay notification', None),
  ('?', 'Every step done?', [('yes', 'Every row has its tick and the main button Done stands beside Back', 'sUb'), ('not yet', 'Each row ticks by itself as Android reports it', None), ('no Wi-Fi', 'Row 3 says "Turn Wi-Fi on" and has no button until it is on', 'sUc')]),
  ('Back', 0, 'Presses Back', 'Your saves, as it was', 's6.3')]),
 ('sUb', 'The Unlock page: every row ticked', 'setup', 'Ub', [
  ('Done', 0, 'Presses Done', 'Back to where it was opened from. Your saves shows the unlocked emulators being looked at, then their marks', 's6.2'),
  ('Back', 0, 'Presses Back', 'The same as Done', 's6.2')]),
 ('sUc', 'The Unlock page: no Wi-Fi', 'setup', 'Uc', [
  ('?', 'Wi-Fi on?', [('yes', 'Row 3 says "Needs Wi-Fi" and has Open again', 'sU'), ('not yet', 'Row 3 says "Turn Wi-Fi on" and has no button', None)]),
  ('Back', 0, 'Presses Back', 'Your saves, as it was', 's6.3')]),
 ('sUd', 'The Unlock page: what Unlock is used for', 'setup', 'Ud', [
  ('Open', 0, 'Presses Open, on Enter the pairing code', 'Android\'s own page for Wireless debugging opens. Nothing in the strip under the rows can be pressed', None),
  ('Back', 0, 'Presses Back', 'Your saves, as it was', 's6.3')]),
 ('s3.14', 'The server page, opened from Settings', 'setup', '3.14', [
  ('Use another', 0, 'Presses Use another', 'The warning of Sign out comes up, with Cancel highlighted', None),
  ('Back', 0, 'Presses Back', 'Settings, at "Server". Nothing is changed', None),
  ('?', 'What is pressed in the warning?', [('Cancel, or B', 'The warning closes. The server stays connected', None), ('Sign out', 'The app forgets the server. Saves, games and earlier saves stay. The page shows the two ways to a server', 's3.15')])]),
 ('s3.15', 'The server page from Settings: not connected', 'setup', '3.15', [
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The app fetches PixelRelay Helper', 's3.3'),
  ('Back', 0, 'Presses Back', 'The part of Settings the page was opened from, which says "Not connected"', None),
  ('?', 'Server found on the network?', [('yes', 'A row for it comes up with Connect, as in setup', None), ('no', 'The strip says so. The two ways stay', None)]),
  ('?', 'Code approved?', [('yes', 'The page shows the "Connected" row, with "Use another"', 's3.14'), ('refused, or run out', 'The row says so, with "Try again"', None)])]),
 ('hw1', 'PixelRelay Helper: start', 'helper', '1', [
  ('Set up server', 0, 'Clicks the card Set up server', 'A page comes at once: the helper looks at the PC', 'hw36'),
  ('Copy games', 0, 'Clicks the card Copy games', 'From where, and to where', 'hw19'),
  (None, 0, 'Presses Tab, then Space', 'Tab goes from one thing to the next, with a thin frame on it. Space presses it', None)]),
 ('hw36', 'PixelRelay Helper: looking at the PC', 'helper', '36', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page. No other page comes up there by itself', 'hw1'),
  ('?', 'What is on this PC?', [('no server', 'The page with the folder', 'hw2'), ('a server that runs', 'The rows of RomM and the account with their ticks. Next leads to the address', 'hw9'), ('a server that is stopped', 'The same rows, with Start', 'hw42'), ('a setup that was begun', 'It goes on at the step it was at', 'hw6')]),
  ('?', 'Does Docker take long to answer?', [('yes', 'The page stays, and its ring turns', None), ('no', 'The next page comes', None)])]),
 ('hw2', 'PixelRelay Helper: where the server goes', 'helper', '2', [
  ('Change', 0, 'Clicks Change', 'Windows\' own window for choosing a folder opens', None),
  ('Next', 0, 'Clicks Next, or presses Enter', 'The first page of the installation steps, each with its reason', 'hw3'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1'),
  ('?', 'Can the folder be used?', [('yes', 'A line says what happens to it, with the free room', None), ('no', 'One line says what is wrong, and Next is dim', 'hw10')]),
  ('?', 'Is a server there that does not run?', [('yes', 'The player is asked which one', 'hw11'), ('no', 'It goes on', None)]),
  ('?', 'Can this PC run it?', [('yes', 'It goes on', None), ('no', 'The page for a known problem says the one reason', 'hw15')]),
  ('?', 'Is Docker there, and virtualization on?', [('yes', 'The first page does not come. The second has Install', 'hw37'), ('no', 'The first page', 'hw3')])]),
 ('hw10', 'PixelRelay Helper: a folder that does not fit', 'helper', '10', [
  ('Change', 0, 'Clicks Change', 'Windows\' own window for choosing a folder opens. With one that fits, Next is lit', 'hw2'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw11', 'PixelRelay Helper: a server is there already', 'helper', '11', [
  ('Select', 0, 'Clicks Select at Use existing server', 'Nothing in it is changed. The page with Start', 'hw42'),
  ('Select', 1, 'Clicks Select at Install new server', 'The setup goes on with a folder of its own. Both stay', 'hw3'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page with the folder', 'hw2')]),
 ('hw35', 'PixelRelay Helper: data of an earlier server', 'helper', '35', [
  ('Select', 0, 'Clicks Select at Install new server', 'The setup goes on with a folder of its own. The previous data is kept', 'hw3'),
  ('Change', 0, 'Clicks Change at Use existing server', 'Windows\' own window for choosing a folder opens. With the folder of that server, it is used as it is', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page with the folder', 'hw2')]),
 ('hw3', 'PixelRelay Helper: installation steps, first page', 'helper', '3', [
  ('Accept Docker terms', 0, 'Clicks the tick box', 'Install lights up', None),
  ('View', 0, 'Clicks View', 'Docker\'s terms open in the browser', None),
  ('Options', 0, 'Clicks Options', 'The two options', 'hw4'),
  ('Install', 0, 'Clicks Install, once it is lit', 'Windows asks for permission', 'hw5'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page with the folder', 'hw2'),
  ('?', 'Is virtualization on already?', [('yes', 'Its row has a tick', 'hw43'), ('no', 'It is the first thing to do', None)]),
  ('?', 'Is Docker on this PC already?', [('yes', 'Its row has a tick, and there are no terms to accept', None), ('no', 'The tick box in its row is empty, and Install is dim', None)]),
  ('?', 'Is Docker there, but closed?', [('yes', 'Install opens it first, and looks again before anything is written', None), ('it finds a server', 'The player is asked which one', 'hw11'), ('it finds data of an earlier one', 'The player is asked what to do with it', 'hw35')])]),
 ('hw43', 'PixelRelay Helper: virtualization is on already', 'helper', '43', [
  ('Accept Docker terms', 0, 'Clicks the tick box', 'Install lights up', None),
  ('Install', 0, 'Clicks Install, once it is lit', 'Docker is installed', 'hw6'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page with the folder', 'hw2')]),
 ('hw37', 'PixelRelay Helper: installation steps, second page', 'helper', '37', [
  ('Install', 0, 'Clicks Install, or presses Enter', 'RomM is set up', 'hw38'),
  ('Options', 0, 'Clicks Options', 'The two options', 'hw4'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page with the folder', 'hw2')]),
 ('hw42', 'PixelRelay Helper: a server that is stopped', 'helper', '42', [
  ('Start', 0, 'Clicks Start, or presses Enter', 'Docker is opened and the server is started', 'hw39'),
  ('Options', 0, 'Clicks Options', 'The two options, or one for a server somebody else set up', 'hw4'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page with the folder', 'hw2')]),
 ('hw4', 'PixelRelay Helper: options', 'helper', '4', [
  ('Start with Windows', 0, 'Clicks the row', 'Its switch changes. The line says what off means', None),
  ('Handheld access', 0, 'Clicks the row', 'Its switch changes. The line says what off means', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The installation steps. The switches stay as they are', 'hw3')]),
 ('hw5', 'PixelRelay Helper: permission required', 'helper', '5', [
  ('Cancel', 0, 'Clicks Cancel', 'The question whether to stop here', 'hw17'),
  ('?', 'What does the player tell Windows?', [('yes', 'The steps of the first page begin', 'hw6'), ('yes, but only after Cancel and Stop', 'Nothing is changed', None), ('no', 'The page "Permission denied". Nothing was changed', 'hw15')])]),
 ('hw6', 'PixelRelay Helper: installing', 'helper', '6', [
  ('Cancel', 0, 'Clicks Cancel, or closes the window', 'The question whether to stop here', 'hw17'),
  ('?', 'Is virtualization on in the PC itself?', [('yes', 'It goes on', None), ('no', 'The page says how to turn it on', 'hw12')]),
  ('?', 'Does Windows need a restart?', [('yes', 'The page for the restart', 'hw7'), ('no', 'It goes on with Docker', None)]),
  ('?', 'Does Docker wait for an answer?', [('yes', 'The page says what it may ask', 'hw13'), ('no', 'It goes on', None)]),
  ('?', 'Did something go wrong?', [('a known problem', 'Its own heading, line and button', 'hw15'), ('anything else', 'The step is named, with the log', 'hw16'), ('no', 'It goes on', None)]),
  ('?', 'Does Docker run?', [('yes', 'The second page comes and goes on by itself', 'hw38'), ('not yet', 'The ring at Docker turns', None)])]),
 ('hw38', 'PixelRelay Helper: installing, second page', 'helper', '38', [
  ('Cancel', 0, 'Clicks Cancel, or closes the window', 'The question whether to stop here', 'hw17'),
  ('?', 'Did something go wrong?', [('a known problem', 'Its own heading, line and button', 'hw15'), ('anything else', 'The step is named, with the log', 'hw16'), ('no', 'It goes on', None)]),
  ('?', 'Does RomM have an account?', [('not yet', 'RomM opens in the browser', 'hw8'), ('yes', 'The page with the address', 'hw9')])]),
 ('hw39', 'PixelRelay Helper: starting, Docker', 'helper', '39', [
  ('Cancel', 0, 'Clicks Cancel, or closes the window', 'The question whether to stop here', 'hw17'),
  ('?', 'Does Docker answer?', [('yes', 'Its row has the tick, and RomM is started', 'hw40'), ('it waits for the player', 'The page says what it may ask', 'hw13'), ('no', 'The page for a known problem', 'hw15')])]),
 ('hw40', 'PixelRelay Helper: starting, RomM', 'helper', '40', [
  ('Cancel', 0, 'Clicks Cancel, or closes the window', 'The question whether to stop here', 'hw17'),
  ('?', 'Does RomM answer?', [('yes', 'Its row has the tick, and the address is looked up', 'hw41'), ('no', 'The page for a known problem', 'hw15')])]),
 ('hw41', 'PixelRelay Helper: starting, the address', 'helper', '41', [
  ('Cancel', 0, 'Clicks Cancel, or closes the window', 'The question whether to stop here', 'hw17'),
  ('?', 'Is there an account?', [('yes', 'The third tick, and then the page with the address', 'hw9'), ('no', 'RomM opens in the browser', 'hw8')])]),
 ('hw17', 'PixelRelay Helper: stop the installation', 'helper', '17', [
  ('Stop', 0, 'Clicks Stop', 'The installation steps, where those that are done have their ticks', 'hw3'),
  ('Continue', 0, 'Clicks Continue, or presses Enter', 'The installation goes on', 'hw6')]),
 ('hw12', 'PixelRelay Helper: virtualization is off', 'helper', '12', [
  ('Restart', 0, 'Clicks Restart', 'Windows asks for permission, and the PC restarts into its BIOS', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The installation steps', 'hw3'),
  ('?', 'Is it on afterward?', [('yes', 'Set up server goes on', 'hw6'), ('no', 'The same page, and its heading is "Virtualization still disabled"', None)])]),
 ('hw7', 'PixelRelay Helper: the restart', 'helper', '7', [
  ('Restart now', 0, 'Clicks Restart now', 'The PC restarts. The helper does not open by itself', None),
  ('Later', 0, 'Clicks Later', 'The window closes. Nothing is lost', None),
  ('?', 'Opened again, was the PC restarted?', [('yes', 'Set up server goes on with Docker', 'hw6'), ('no, or only shut down', 'Set up server leads to this page again', None)])]),
 ('hw13', 'PixelRelay Helper: Docker action required', 'helper', '13', [
  ('Show Docker', 0, 'Clicks Show Docker', 'Docker\'s window comes to the front', None),
  ('Cancel', 0, 'Clicks Cancel', 'The question whether to stop here', 'hw17'),
  ('?', 'Does Docker run now?', [('yes', 'It goes on by itself with RomM', 'hw38'), ('its window was closed', 'The page "Docker not running"', 'hw15')])]),
 ('hw15', 'PixelRelay Helper: a known problem', 'helper', '15', [
  ('Try again', 0, 'Clicks Try again, or presses Enter', 'It goes on at the step where it stopped', 'hw6'),
  ('Details', 0, 'Clicks Details', 'The last lines of the log', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The installation steps', 'hw3')]),
 ('hw16', 'PixelRelay Helper: something went wrong', 'helper', '16', [
  ('Try again', 0, 'Clicks Try again, or presses Enter', 'It begins at the step that is named', 'hw6'),
  ('Copy', 0, 'Clicks Copy', 'The lines are copied, without the name of the Windows user', None),
  ('Open log', 0, 'Clicks Open log', 'The whole log opens', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The installation steps', 'hw3')]),
 ('hw8', 'PixelRelay Helper: the account', 'helper', '8', [
  ('Open again', 0, 'Clicks Open again', 'RomM opens in the browser once more', None),
  ('Close', 0, 'Clicks Close', 'The window closes. Set up server leads back to this page', None),
  ('?', 'Is the account made?', [('yes', 'It goes on by itself', 'hw9'), ('not yet', 'The page waits', None)])]),
 ('hw9', 'PixelRelay Helper: the server is ready', 'helper', '9', [
  ('Copy', 0, 'Clicks Copy', 'The address is copied, and the button says Copied', None),
  ('Open folder', 0, 'Clicks Open folder', 'The folder of the server opens in Windows', None),
  ('Copy games', 0, 'Clicks Copy games, or presses Enter', 'From where, and to where, with this server in To', 'hw18'),
  ('Close', 0, 'Clicks Close', 'The window closes. The server goes on running', None),
  ('?', 'Can handhelds reach it?', [('yes', 'The page stays as it is', None), ('no', 'A row says why, with a button', 'hw14'), ('they are not to', 'The address is for this PC only', 'hw44')])]),
 ('hw44', 'PixelRelay Helper: ready, for this PC only', 'helper', '44', [
  ('Copy', 0, 'Clicks Copy', 'The address is copied, and the button says Copied', None),
  ('Open folder', 0, 'Clicks Open folder', 'The folder of the server opens in Windows', None),
  ('Copy games', 0, 'Clicks Copy games, or presses Enter', 'From where, and to where, with this server in To', 'hw18'),
  ('Close', 0, 'Clicks Close', 'The window closes. The server goes on running', None)]),
 ('hw14', 'PixelRelay Helper: handhelds cannot reach it yet', 'helper', '14', [
  ('Allow', 0, 'Clicks Allow', 'Windows asks for permission, and handhelds can reach the server', 'hw9'),
  ('Copy games', 0, 'Clicks Copy games, or presses Enter', 'From where, and to where', 'hw18'),
  ('Close', 0, 'Clicks Close', 'The window closes. On this PC the server works', None)]),
 ('hw19', 'PixelRelay Helper: copy games, nothing chosen', 'helper', '19', [
  ('PC', 0, 'Clicks PC', 'It is chosen. Browse then chooses a folder on the PC', 'hw18'),
  ('Browse', 0, 'Clicks Browse, with nothing chosen above', 'Nothing. It is dim', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1'),
  ('?', 'Is the server\'s folder found?', [('yes', 'It is filled in as soon as Server is chosen', None), ('no', 'The field says "Select folder"', None)])]),
 ('hw18', 'PixelRelay Helper: copy games', 'helper', '18', [
  ('PC', 0, 'Clicks a kind', 'It is chosen, and the field under it is for its folder', None),
  ('Browse', 0, 'Clicks Browse', 'Windows\' own window for choosing a folder opens', None),
  ('Find games', 0, 'Clicks Find games, or presses Enter', 'The folder is looked through', 'hw24'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1'),
  ('?', 'Is Handheld chosen, and Browse pressed?', [('yes, and one is there', 'The list of the handhelds', 'hw22'), ('yes, and none is there', 'The list is empty and fills by itself', 'hw23'), ('no', 'Windows\' window for a folder', None)]),
  ('?', 'Can the folder be used?', [('yes', 'Find games is lit', None), ('no', 'One line says why', 'hw21')])]),
 ('hw20', 'PixelRelay Helper: copy games, from the server', 'helper', '20', [
  ('Find games', 0, 'Clicks Find games, or presses Enter', 'The server\'s games are compared with those of the handheld', 'hw26'),
  ('Server', 0, 'Clicks Server in To, while it is chosen in From', 'Nothing. It is dim', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw21', 'PixelRelay Helper: a folder that is not there', 'helper', '21', [
  ('Browse', 0, 'Clicks Browse', 'Another folder can be chosen', 'hw18'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1'),
  ('?', 'Is the folder there again?', [('yes', 'The line goes, and Find games is lit', 'hw18'), ('no', 'Find games stays dim', None)])]),
 ('hw22', 'PixelRelay Helper: which handheld', 'helper', '22', [
  ('Pocket Duo', 0, 'Clicks a handheld on the cable', 'Its folders are shown, and the player picks the one with its games', 'hw20'),
  ('Nova', 0, 'Clicks a handheld over Wi-Fi', 'No folder is asked for. PixelRelay knows its console folders', 'hw20'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'From and To, as they were', 'hw18')]),
 ('hw23', 'PixelRelay Helper: which handheld, none found yet', 'helper', '23', [
  ('USB mode File transfer', 0, 'Connects a cable and chooses File transfer on the handheld', 'A row for it comes by itself', 'hw22'),
  ('Use helper in PixelRelay', 0, 'Presses Use helper in the app', 'A row for it comes by itself', 'hw22'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'From and To, as they were', 'hw18'),
  ('?', 'Is its USB set to charging only?', [('yes', 'Windows shows none of its storage, and no row comes', None), ('no', 'Its row comes', None)])]),
 ('hw24', 'PixelRelay Helper: looking', 'helper', '24', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'From and To. The looking ends', 'hw18'),
  ('?', 'What is there to copy?', [('games for the server', 'They stand there by console', 'hw25'), ('games for a handheld', 'They stand there by console, to be ticked', 'hw26'), ('every game is there already', 'The page says "No games to copy"', 'hw28'), ('no games', 'The line says "No games in folder"', None)])]),
 ('hw25', 'PixelRelay Helper: what was found', 'helper', '25', [
  ('Add folder', 0, 'Clicks Add folder', 'Another folder is looked through as well, and the numbers grow', 'hw24'),
  ('Show', 0, 'Clicks Show', 'The files to check', 'hw29'),
  ('Copy games', 0, 'Clicks Copy games, or presses Enter', 'The games are copied, each into its console\'s folder. The files in the player\'s folder stay', 'hw30'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'From and To, as they were. Nothing was copied', 'hw18'),
  ('?', 'Room for the games?', [('yes', 'Copy games is lit', None), ('no', 'The side they go to says "Too full", and Copy games is dim', 'hw27')])]),
 ('hw26', 'PixelRelay Helper: to a handheld, consoles', 'helper', '26', [
  ('Game Boy Advance', 0, 'Clicks a console', 'Its tick is set, or taken off. The count and the size change with it', None),
  ('Copy games', 0, 'Clicks Copy games, or presses Enter', 'The games of the ticked consoles are copied, each into its console\'s folder on the handheld', 'hw30'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'From and To, as they were. Nothing was copied', 'hw20'),
  ('?', 'Is a console ticked, and does it fit?', [('yes', 'Copy games is lit', None), ('none is ticked', 'Copy games is dim', None), ('it does not fit', 'The handheld\'s part says "Too full", and Copy games is dim until a tick is taken off', None)])]),
 ('hw27', 'PixelRelay Helper: not enough room', 'helper', '27', [
  ('Copy games', 0, 'Clicks Copy games', 'Nothing. It is dim', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'From and To. Nothing was copied', 'hw18')]),
 ('hw28', 'PixelRelay Helper: nothing to copy', 'helper', '28', [
  ('Add folder', 0, 'Clicks Add folder', 'Another folder is looked through as well', 'hw24'),
  ('Show', 0, 'Clicks Show', 'The files to check', 'hw29'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'From and To, as they were', 'hw18')]),
 ('hw29', 'PixelRelay Helper: the files to check', 'helper', '29', [
  ('Console', 0, 'Clicks the choice of a folder', 'A list of consoles opens. One answer is for the whole folder', None),
  ('Damaged', 0, 'Reads the reason of a file', 'Nothing to press. The file stays where it is', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page from which Show was pressed', 'hw25')]),
 ('hw30', 'PixelRelay Helper: copying', 'helper', '30', [
  ('Stop', 0, 'Clicks Stop', 'Disko stands still, and the count says how many were copied. What arrived whole stays', 'hw31'),
  (None, 0, 'Presses Esc', 'Nothing. Only Stop ends the copying', None),
  ('?', 'Was the cable pulled out?', [('yes', 'The copying stops. What arrived whole stays', 'hw32'), ('no', 'It goes on', None)]),
  ('?', 'Is every game copied?', [('yes', 'Disko has arrived at the end of the line', 'hw33'), ('all but some', 'The run went on without them. Each has its reason behind Show', 'hw34'), ('not yet', 'He goes on along the line with the count, and each console gets its color with its first game', None)])]),
 ('hw31', 'PixelRelay Helper: stopped', 'helper', '31', [
  ('Copy games', 0, 'Clicks Copy games, or presses Enter', 'It goes on with what is left', 'hw30'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'From and To. The games that were copied stay', 'hw18')]),
 ('hw32', 'PixelRelay Helper: cable pulled out', 'helper', '32', [
  ('Not connected', 0, 'Connects the cable again', 'Copy games is lit, and goes on with what is left', 'hw31'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'From and To. The games that were copied stay', 'hw18')]),
 ('hw33', 'PixelRelay Helper: done', 'helper', '33', [
  ('Open RomM', 0, 'Clicks Open RomM', 'RomM opens in the browser. Scan there shows the new games', None),
  ('Copy more', 0, 'Clicks Copy more', 'From and To', 'hw18'),
  ('Close', 0, 'Clicks Close, or presses Enter', 'The window closes', None),
  ('?', 'Where did the games go?', [('to the server', 'The line about Scan stands at the foot', None), ('to a handheld', 'The foot has only the two buttons', None)])]),
 ('hw34', 'PixelRelay Helper: done, some not copied', 'helper', '34', [
  ('Open RomM', 0, 'Clicks Open RomM', 'RomM opens in the browser. Scan there shows the games that were copied', None),
  ('Show', 0, 'Clicks Show', 'The files to check. Each game that was not copied is there with its reason', 'hw29'),
  ('Copy more', 0, 'Clicks Copy more', 'From and To', 'hw18'),
  ('Close', 0, 'Clicks Close, or presses Enter', 'The window closes', None)]),
])
