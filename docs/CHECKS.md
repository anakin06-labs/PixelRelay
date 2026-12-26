# The checks behind each requirement

[REQUIREMENTS.md](REQUIREMENTS.md) says what the app has to do. This file names the
tests that prove it. `bash android/qa/check.sh` runs them and prints how every
requirement stands; a result from an earlier build does not count.

- `pc:` a test in `android/core` (part of its name is enough).
- `app:` a test of the app's engine in `android/app`.
- `device:` a scenario in `android/qa/scenarios.sh`, run on a real device.
- `server:` the app's server code against a real RomM, by `python server/try-romm.py`.
- `person:` somebody who looks at every screen. No script can judge that.
- `none`: not covered yet.

### SETUP-1 Setup asks for three things and ends with the truth
- app: nothing is sent or fetched before a server is connected
- app: setup asks nothing about emulators, and ends with what the app found
- app: setup's last page says an emulator is found, starts at its first save, or needs Unlock, and never shows a save's trouble
- app: setup's last page says saves sync by themselves only when an emulator's saves were found
- app: setup skips the games folder step when a folder is already known, and counts its steps honestly
- app: setup waits only for Files and Background, says why before Android asks, and leaves Unlock to where saves are locked
- person: walk
- pc: a plan says what would be sent and fetched, and does neither
- pc: a plan shows a save that would arrive for a game not saved here, without creating it
- pc: a plan shows a conflict without recording it
- pc: a plan shows a save that was changed a moment ago too
- pc: pairing asks only for the scopes a backup needs and builds the approval address
- pc: polling reports waiting, refusal, expiry and approval

### SETUP-2 Unlock opens every locked emulator at once
- app: the pairing step names both presses, in order
- app: the unlock page names both presses before the user leaves the app
- pc: the gate holds exactly the app-storage emulators that are not added, while the device is locked
- pc: unlocking opens the gate for every emulator behind it at once
- pc: one that is not supported has nothing to press, and one behind the unlock offers it without asking
- app: an emulator whose saves Android locks says that it needs Unlock, never that the user should save once
- device: s_locked_screens
- pc: a whole sync through the copy sends the folder's save and puts a newer one back in the folder
- pc: a save fetched into the copy on a pass that was cut short is still put in the folder
- pc: a save that could not be put back is put back on the next look
- pc: but not over a save the emulator has written since
- device: s_every_emulator
- app: an emulator used with nothing new in the folders that can be read says that it needs Unlock

### SETUP-3 The server's games come from the PC
- app: setup's last page says how many games are not on the server in plain grey, with one sentence and nothing to press
- app: setup's last page fits every kind of user - a filled server, games only here, games only there, and none anywhere
- pc: the server's own pages open in the browser, never inside the app
- app: two new devices with different games need no first sync between them
- person: walk
- app: setup's last page shows its work as it goes, and says what came of it once, as a sentence

### SETUP-4 A server can be set up without knowing how
- pc: the server helper brings the server back after a restart
- pc: the server helper leaves the console folders and the games to RomM
- pc: the server helper ends with the same steps as the README
- app: a pairing code that ran out is said, and a new one is given only when asked
- app: the installer for a server is fetched on the PC from the project's page, and the app carries no copy of it

### SETUP-5 Another server gets everything
- app: every emulator's states are found from where its saves are, and sync without being asked about
- app: nothing of the old server is left after another is connected
- pc: after a new server or folder, a save missing here arrives from the server
- pc: another server gets every save under its own game, and none is put in place for another
- pc: another server with other numbers, and both games have a save here
- app: connected to another server, nothing goes on that was on its way to the one before
- pc: what one server agreed to says nothing on another server, also after the folder was changed

### FIND-1 An emulator is found by itself
- pc: counting changes nothing on the storage, and makes no folder
- pc: whether an emulator is set up is never part of a row
- pc: the app reads no settings file but RetroArch's
- pc: giving a folder makes it Ready, and removing it offers it again
- app: an installed emulator whose saves are found is added by itself, with nothing asked
- app: an installed emulator with no saves found waits, and is added at its first save
- app: an emulator turned off is not added again by finding its saves
- pc: the number on a folder leads to the saves below it, and nothing else is counted
- device: s_screens
- pc: saves are found below a place by the emulator's own layout, however deep
- app: a folder that only looks like an emulator's saves is not taken for them
- pc: saves in two folders are two answers, and none is chosen
- pc: where there is no save yet there is no answer
- app: an emulator's saves are looked for in its own storage and where the games are, and nowhere else
- app: saves found in two folders are not asked about, and the one the emulator writes to next is taken
- app: an emulator is not looked for again on a timer, only after it was used
- pc: saves sorted into core folders are found with their folder
- pc: saves sorted by both ROM folder and core are found
- app: a folder that appears later is picked up by itself and its saves are sent
- app: an emulator waiting for its first save is shown, and nothing is asked
- app: every emulator has a way to be known before its first save
- app: RetroArch is looked for until its settings can be read, however long that takes
- app: an emulator is known by the folders it made when it was opened, before there is a save
- app: an emulator whose folder the user picks is found by what it made there, wherever that is, and not RetroArch's own
- app: of two folders an emulator could be using, the one it writes in as it is opened is taken
- app: a new device gets the save of a game before the game is first played
- app: RetroArch's save states are looked after from the first look, where its settings say
- pc: a PS2 emulator that has no memory card yet gets one with the server's save on it
- app: an emulator pointed at a place above its saves is synced from where they are, and the place is said
- app: with no save yet nothing is claimed, and a save that appears later is found by itself
- app: an emulator still waiting for its first save is told to save once when it opens
- pc: saves in one flat folder are found without a folder
- pc: an empty or missing folder gives an empty result
- pc: the saves folder shows the saves that are in it
- pc: a folder counted from further up gives the same count as the folder itself
- pc: every emulator has a layout for never having been opened, and there is then nothing to point at
- app: an emulator's own folder inside the folder RetroArch saves in is that emulator's, as on a card with one saves folder
- app: RetroArch's own PSP core keeps its folder, under its own name or where RetroArch's record shows it played
- app: wherever a folder is put and wherever it is moved to, its emulator's saves are found and followed
- app: the folder the user gave an emulator in Android's folder picker is its folder, whatever else looks like one
- app: whose a folder is comes from evidence, and another emulator's folder inside RetroArch's is not read as RetroArch's
- app: while RetroArch keeps its saves beside the games, a save beside a game is not taken for another emulator's
- app: every emulator is found by its own evidence, on whichever storage and in whatever folder that is
- pc: a PlayStation 3 or Vita game folder is not taken for a PSP save

### FIND-2 A game's save is followed to where its emulator writes it
- pc: changed to an empty folder, sync goes on and the save comes down into it
- pc: an empty folder is not refused because another emulator has saves
- pc: changed to a folder with a different save, the person is asked and nothing is overwritten
- pc: a folder that lost its saves by itself is filled again
- app: changing to an empty folder does not stop sync, and the save comes down into it
- app: what was said of the saves in the old folder goes with it
- app: a save seen in another folder moves the emulator there, and a different save there is a clash
- app: an emulator used with no new save in its folder is looked for again, and followed to a save written elsewhere
- app: a look after a use goes by what changed during it, not by what was there before
- app: after a use, a save written anywhere on the device is found
- app: every emulator's saves are looked for after a use, wherever it wrote them
- app: RetroArch's saves kept beside the games are synced there, in every games folder
- pc: kept with the games, saves are sorted from each game's own folder as RetroArch sorts them anywhere
- pc: a save goes between a device that keeps saves with the games and one that does not, both ways
- app: kept with the games and sorted by core, a save is in the core's folder there, and another emulator's folder there stays its own
- pc: the folders RetroArch saves to are read from its settings, and nothing is made up
- app: RetroArch's folder is followed by itself, and said afterwards with the reason
- app: a different save in the folder RetroArch moved to is asked about, not overwritten
- app: a folder RetroArch names that is not there stops RetroArch, and the old folder is kept
- app: settings that were read before and cannot be read now stop RetroArch
- app: settings never readable, or that name no folder, leave the folder that was given
- app: the save states folder is followed too, and an empty one is not taken for deleted states
- pc: of a game's files in two folders, the one its emulator wrote is the save, and other games stay where they are
- pc: a save that turns up in another folder is a save of its own, however new it is
- pc: a save known in both folders goes on from whichever its emulator writes
- pc: a save is kept the same in every folder its emulator saves in, and a copy that is not known is left alone
- pc: a file the app wrote itself is not taken for the emulator's
- pc: a save its emulator has to make the file for waits alone, and is put in once the file is there
- pc: a save named srm and one named sav are the same save, on every device
- pc: on made-up play, no progress is ever replaced unasked
- app: a save beside its game is followed there, whichever name it has, and a blank one elsewhere is not it
- app: saves copied to another folder and played on there go on from the copy, with nothing asked
- app: a save written elsewhere moves that game alone, and a different save there is a clash
- app: a game whose save lies in two folders is not called synced until its emulator was seen to write one
- pc: a save that moves to another folder keeps its history and is still checked
- app: a saves folder switched inside an emulator is followed as the emulator is left, by the look at that emulator alone
- app: a save folder picked for one game inside the emulator is that game's save, wherever it is and whatever it is called
- app: the copies an emulator makes of its saves under other names are not a place it saves in

### FIND-3 A save lands where the emulator will open it
- pc: a save arrives in the folder RetroArch played that game from here
- pc: two games by one name on two systems keep a save each, and each arrives where it is told apart
- pc: of two games by one name in one folder without sorting, the one on this device has the save, and with both here none is guessed
- pc: a save for a game not played here arrives in the folder used for its system
- pc: a save missing where it is played is put back there, whatever old copies other cores' folders still have
- pc: with nothing in RetroArch's list, a save comes down where it went up
- pc: a save already here is copied to the folder the game is now played from, and the old file stays
- pc: RetroArch's list is read newest first, by game and by system
- pc: a folder in RetroArch's list that is not here is not used
- pc: how RetroArch sorts saves decides the folder when its settings can be read
- pc: a damaged or strange list says nothing
- device: s_two_cores
- pc: a save comes down onto the card of the emulator it went up from, and no other
- pc: a folder name that could point outside the saves folder is never used
- pc: a name from the server that could point outside the folder is never used as a file name
- pc: a folder here under other capitals is that folder, not a second one
- app: a save from another device comes down into the folder it went up from, made if it is not there
- app: a save from another device comes down into the folder RetroArch plays the game from
- device: s_join
- pc: a save arrives in the folder it was sent from when this device has no folder for its system
- pc: a folder this app has no list entry for is still the place, because the save says so
- pc: an empty saves folder takes the save where it was sent from
- pc: a device that keeps its saves flat takes the save at the top, whatever folder it was sent from
- pc: this device's own single folder for the system is used, and the server is not asked
- pc: with two folders here for the system, the one the save was sent from is used
- pc: a save sent from the top of a saves folder comes down at the top when nothing here says where
- pc: the save is named as this device's game file is, when that is the same name in other capitals
- pc: a file already where the save would go is never written over
- pc: a folder this app made for a download does not make it look as if saves are sorted here
- pc: saves sorted by both games folder and core come down in both
- pc: the name of the game's file on this device counts, and what the server calls it does not
- pc: a save arrives for a game never played here when its place is certain
- pc: a save does not arrive when its place would be a guess
- pc: an empty saves folder takes arriving saves when the emulator's own settings say how it is laid out
- pc: each layout, set up and synced against a device that was there first

### FIND-4 An emulator works fully, or it is "Soon"
- pc: whether an emulator is set up is never part of a row
- pc: a decision about one emulator's save is carried out on that emulator's card
- pc: an emulator the app cannot look after is only ever Soon, in the quiet line
- app: every emulator the app calls working is one the device checks prove with a real save
- device: s_every_emulator
- device: s_card_wait (armsx2)
- device: s_card_wait (nethersx2)
- app: the README names the same game files for each emulator as the app does
- person: an emulator's page shows its game files
- pc: a Peanuts Native game's number is read from its own game file, whatever comes first in it
- pc: Peanuts Native's saves are told by their number, and what it keeps beside them is left alone
- app: a Switch emulator is Soon, and one added before is no longer looked after
- pc: the list of emulators is well formed, and no app is listed twice
- pc: an emulator taken out on purpose is not in the list, and is not added again
- app: an older list does not bring back an emulator that was taken out
- app: a newer list of emulators is taken once a day, also on a device where that was once switched off
- app: a system whose saves are Soon is never called safe, and its saves are left alone

### FIND-5 Two versions of one emulator share a save
- app: two versions of one emulator are two rows that share one save
- app: a version beside another keeps what the first one was given

### FIND-6 One switch turns an emulator off
- app: an emulator turned off and on again goes on in the folder it had
- app: an emulator that was paused by an earlier version is off, and stays so
- app: removing an emulator takes its saves off every list at once and leaves its files alone

### FIND-7 A change inside an emulator does not go unnoticed
- pc: an emulator is opened when it comes up from another app, not each time its own pages change
- pc: no new save is said only of an emulator that was left, opened after its last save and after its folder was given
- pc: five openings without a save, each 12 hours after the last counted, are a flag, and openings close together are one
- pc: a new save or another folder starts the count again
- pc: the number of openings and the hours between them can be others
- app: both numbers can be changed, and what was counted is counted again by them
- app: an emulator opened without a new save no longer counts as all good, until a save or a folder comes
- app: it is flagged at the fifth opening in a row, said once on the home page, and a save ends it
- app: without usage access nothing is claimed of an emulator
- app: RetroArch is not asked about while its folder is followed
- app: a wrong folder given here is put right, and the reason is that one

### MATCH-1 A game is known by its signature, never by its name
- app: a server that does not hand over pieces of a game still has it recognised, or nothing is claimed
- pc: a save or a save state beside a game is not listed as a game, whichever emulator made it
- pc: device and server games are put side by side
- pc: links are kept on the device and dropped only for a reason
- app: games are the files in the folders given, tied to the server's by the app itself
- app: a game with saves in two emulators is the same game for both, and has its picture on each page
- pc: the same contents under another name are the same game, and the same name with other contents is not
- pc: a compressed copy is another game than the plain one, and so is one packed otherwise
- pc: a difference anywhere in a large file is found, by the whole of it, and that wins over the pieces
- pc: the same game twice on the server is one game for every device
- pc: with the server away nothing is concluded, and what was found before still holds
- pc: a file replaced under the same name is looked at anew
- pc: nothing is read of games that are not asked about, and nothing is read twice
- pc: a game of several files is known by the files that hold it, whatever its sheet is called
- pc: in any library each file is tied to the server's game of the same contents, and to no other
- pc: what a file was found to be goes before any name, and a likely one is only called likely
- pc: a file of the same name that is another game stands beside the server's
- pc: the server's file of a game is replaced by another version, and the one here is that game no longer
- pc: a game the server had a wrong file of is found once that is put right
- pc: a server that answers oddly does not hide a game for good
- pc: every piece of a file counts, wherever it differs
- pc: a file that is gone is not compared, and is the same game when it is back
- pc: some of a game's files are that game's begun upload only under the name it was begun with
- pc: a file that arrived is held to the server's, a checksum where there is one and its pieces otherwise
- pc: a small file is held to the server's checksum at once, so a difference between its pieces is seen
- pc: a game changed while the whole of it is read is not concluded on

### MATCH-2 A save belongs to the game its emulator made it for
- app: a game here beside another one of its name on the server stays apart, and its save does not go to the other
- app: a game comes down beside another one of its name, and its save comes to it and not to the other
- app: saves and save states reach a game that has another name here, both ways
- app: two different files of one title are two games on every page, each with its own save
- app: two games of one name are counted as two, and neither is opened or shown in place of the other
- pc: a game's folders are packed into one bundle, and a bundle the sync replaced is unpacked over them
- pc: each emulator's rule says which game a save file belongs to, and leaves other files alone
- pc: a save reaches a device where the game has another name, both ways
- pc: saves of two games that share a name never meet
- pc: a game renamed on the device keeps its save, and its history
- pc: another game's file put under the same name does not get the old game's save sent as its own
- pc: a game inside an archive is found by the name the emulator gives the save
- pc: with the server away a save waits, and is sent to its own game afterwards
- pc: two games of one name on two systems each keep their own save when the folder says which
- pc: an emulator's bundle goes to the same game under each device's own name for it
- pc: whatever two devices call their games, each game has one save, the one last played
- pc: a save is named as this device's game file is, whatever the game is called on the server
- device: s_every_emulator
- pc: a game's code is read from its disc image
- pc: in a folder of saves named after their games any file or folder is its game's save
- pc: a switch save is filed under this device's own profile
- pc: the profile is read from the emulator's own list
- pc: a switch game's number comes from its ticket or its name
- pc: the rules for melonDS and Gopher64 name the game each save file is for
- pc: an n64 game's fingerprint is read from the game file
- pc: a record kept under the file's path is carried over
- pc: a game of the same name on a system the core cannot run is not the save's
- pc: a save from a core this app does not know is its file's all the same
- pc: progress in the version here does not go to the one the server has now
- pc: a server set up anew at the same address gets every save under its own game
- pc: two games that take turns under one name each keep their own save
- pc: a game is renamed and another gets its name, and the save goes with the first
- pc: an old copy of a save in another core's folder is not the save of the game that comes next
- pc: a game replaced and played with the server away has a save of its own
- pc: a game replaced by one of the same size and time sends nothing to the one before
- pc: two kinds of file of one disc take turns under one memory card, each with its own save
- pc: a game still being copied in is not taken for another game
- pc: the save of a patched disc of the same size is not sent before all of the file was read
- pc: nor does the original's save come for it
- pc: a game removed from here, its save changed, comes back under another name with that save
- pc: the save of a replaced game is not taken for that of the next one, which the server does not have
- pc: the history kept for a game the server lacks does not become the next game's
- pc: a game whose save made way has none here until it is back
- pc: a state recorded before its game's signature was known stays that game's when another takes the name
- pc: saves of two games the server lacks that take turns under one name are kept apart

### MATCH-3 A game has one save in each emulator
- pc: two cores on two devices play one save, and it goes back and forth between them
- pc: a copy the user made beside the save is never sent and never written
- pc: a save started over in another core's folder is asked about, and neither is lost
- pc: an old copy left in the folder of a core used before is brought up to date when it is played again
- pc: what earlier versions kept by folder is carried over with its history
- pc: every send of a game's save is filed under one name on the server, whichever core played it
- app: a game keeps its slot on the server when this device plays it with another core
- app: of what earlier versions filed by folder, the newest is the save
- pc: the same game on two emulators' cards is two saves, each sent to its own line
- pc: each emulator's pass sees only its own records, and neither calls the other's save gone
- pc: a clock file is sent with its save and arrives with it
- pc: a clock moves only when its save moves, so two devices never send theirs back and forth
- pc: the server is asked once however often a folder is looked at, and a clock is not written under an open emulator
- pc: a save that is here without its clock is given it
- app: a clock file beside a RetroArch save reaches the server with it
- pc: a clock that was cut off on its way is sent at the next look, also after a restart
- pc: saves with other endings are found, and a file kept beside the usual save is not a second save
- pc: the same save folders always pack to the same bytes, and unpack to what went in
- pc: a save that is one file among many is bundled and put back without touching its neighbours
- pc: a save that is one file at the top of its folder is bundled and put back
- pc: a mapped tree keeps saves under shared names
- pc: two saves for one game are not both uploaded
- pc: progress in one emulator is sent on its line and leaves the other's save alone
- pc: two emulators' saves of one name, for a game not on the server, keep apart
- pc: two clocks cut off in one look are both sent at the next
- pc: a clock that could not be fetched or put in place yet comes at a later look, over the old one and after a restart
- pc: a clock still owed is given up when another device's save arrives, and that one's clock comes
- pc: of a game's saves in several lines of RetroArch's the newest is the save
- pc: the clock that arrives is the one sent with the save that arrived, not one the server had before

### MATCH-4 Only the games on the device count
- pc: a save whose game is not on this device is not shown, kept or sent, and its file is left alone
- pc: a save with no known game that is written again is said to be not synced
- pc: what was played before a game was removed is still sent, and nothing is shown of it
- pc: a save on a card whose game is not on this device is not shown or kept
- pc: a save state whose game is not on this device is not shown
- pc: a save arrives only for a game whose file is on this device
- pc: a state for a game that is not on this device is not fetched
- pc: a save that is gone together with its game stays away, and comes back with it
- pc: a save gone from a memory card together with its game stays away, and comes back with it
- pc: no save arrives, and none is taken for gone, while the games cannot all be read
- pc: the card with the games is out and comes back, with a save changed meanwhile
- pc: a newer save waits on the server for a game that is not here, though its old save is
- pc: with a games folder out, a game that is not seen is neither here nor gone
- pc: a newer card save waits on the server for a game that is not here
- pc: nothing is said of a state whose game has made way for another
- app: no page lists saves without a game

### SYNC-1 Saves sync by themselves
- pc: progress made on one device arrives on the other without being asked for
- pc: normal play is not suspicious
- app: with the server out of reach a change is recorded, and sent when it is back
- device: s_up
- device: s_down
- pc: no screen and no part of the engine keeps one save out of sync
- pc: a new device with its own different save never overwrites the server or itself
- app: saves sync from the first look after a server is connected, with no plan
- app: on a new device, a differing save is a clash, not an upload over the server's
- pc: a save that could not arrive while the emulator was open arrives on a later pass
- pc: devices that start with the same save agree without sending anything
- pc: a first save is uploaded and then not uploaded again
- pc: a refused upload is stored when the server already holds the same bytes
- pc: a paused device records changes but sends and fetches nothing
- pc: a device whose save already matched the server's can still send its next change
- app: Pause counts in the middle of a look, and Resume goes on
- pc: Pause in the middle of a look at a memory card stops the rest of it
- pc: Pause in the middle of a look at save states stops the rest of it

### SYNC-2 A save follows you in seconds
- pc: a file still being written is left alone
- pc: a card that is still being written is left alone
- pc: after a fetch, a save is only a clash when its emulator ran all the while and the game was not started since
- pc: a save is not written while its emulator is open, and is written once it closes
- pc: a game that saves its old progress over a save fetched under it is a conflict, not progress
- device: s_open_wait
- app: a save sent by another device is noticed without being told
- app: a memory card save sent by another device is noticed without being told, and Disko does not call the earlier one synced
- app: a save written as its emulator closes is looked at again in seconds
- app: a save written while its emulator stays open is looked at in seconds, and one written without end once a minute
- app: a look asked for one emulator sees to that emulator alone, and asks the server for no games again
- app: a save is read a second after its emulator was left, and two seconds after it was written while open
- app: a save written while everything is being looked at is seen to before the rest, and the rest still is
- app: another device is told which emulator's save went, and looks at that one alone
- pc: an emulator that was left is noticed however late Android says so, and once
- pc: the first change after a rest is read in seconds, and a save written all the time is not read at every write
- device: s_idle
- pc: a file time ahead of the clock is confirmed by a second look, not waited on forever
- pc: a file time ahead of the clock that keeps changing keeps waiting
- pc: the old save being taken away as this app puts the new one in its place is not news of the emulator
- app: waking the device or its network coming back starts no look unless a save changed

### SYNC-3 A save made just before sleep still goes
- app: a device put to sleep right after a save is kept awake until it is sent, and no longer
- app: asleep, a second save soon after another is sent without the long wait
- app: a save state made just before sleep goes before the device is let go
- app: the service hears the screen go off, and what is written after it
- device: s_sleep

### SYNC-4 Away from the server, nothing is lost and it is said
- pc: a server found away is not tried again for a moment, then is
- pc: a server that takes the call and says nothing is given up on, not waited for without end
- app: the server being away is one line in the activity list, however many emulators and looks there are
- app: save states found the server away before any look did, and say nothing of their own
- app: a server that goes away in the middle of a look is said the same one way
- device: s_offline
- app: away from the server, the games are its kept list, and no game's files are asked about
- pc: away from the server a change waits, and while paused nothing moves
- pc: a save is captured on the device even when the upload cannot reach the server
- pc: a save made away from the server is recorded and sent later
- pc: a save changed away from the server and then missing comes back as it was played, not as the server has it

### SYNC-5 "Synced" is only said when it is true
- app: a folder found alone by looking is trusted at once, and a place pointed at only once a save is seen there
- app: a version the user decided against sending is not called synced
- app: Disko says the same of a folder not yet trusted, whether or not the game is known
- app: a game is called synced only once its emulator's folder is trusted
- app: an emulator is seen to save by a save that appears or changes after it was first looked at
- app: a save written behind the unlock is noticed while its emulator is open, and Disko does not call it safe meanwhile
- app: where an emulator saves is not known yet, Disko says that the server has a save for the game
- pc: what a person is shown after each thing they may do to a folder
- pc: Ready means it can sync right now
- pc: the same game here under two names, and the save of the second is kept and said
- app: an emulator that lost every save at once gets them back, and one whose look failed is not called synced until a look goes well
- app: while the server is away or refuses this device nothing is called synced, and its games are still known

### SYNC-6 The app is light, and the user goes first
- app: one look asks the server for each list once, however many emulators there are
- pc: a list is asked for again once something was sent
- pc: memory card saves of many games are asked for in one question, and a game that is gone takes none with it
- app: a device does not answer its own message that something changed
- app: what a person presses is done before a look that is under way goes on, and the look is then finished
- app: a press does not wait for the search of the whole device
- app: only where an emulator can write is searched, not what other apps keep
- app: a look that moves nothing never says syncing, one that moves a save does, and so does one that was asked for
- pc: the copy holds the folder's saves, with their own times, and nothing else
- pc: a file that has not changed is not read again, and one that has is
- pc: only what changed in the copy is put back, and a look that changed nothing writes nothing
- pc: a save gone from the folder is gone from the copy, and one removed from the copy is removed there
- pc: and not over a save the emulator has written since that pass

### SYNC-7 It keeps running
- app: saves sync from the first look after a server is connected, with no plan
- person: walk
- app: put on the launcher's list, everything already on it stays, and it is put there once
- app: only a launcher that can force-stop an app is dealt with
- device: s_closed
- pc: a damaged record is set aside and the app starts again instead of failing for good
- pc: the record survives a restart of the app

### SAFE-1 No save is overwritten without a copy
- pc: of two saves the server took in the same second the later one is current, in whatever order it lists them
- pc: two or three devices through random plays and syncs never lose a save
- pc: both devices changed one game, and neither is lost
- pc: the version replaced by a fetch is kept on the device
- pc: a new device with its own different save never overwrites the server or itself
- pc: as many versions of a save are kept as the user chose, and never fewer than five
- device: s_clash
- pc: whatever is done to the folders, a sync never destroys a save, mixes two games or stops working
- pc: a save of several files stopped halfway is finished before the folder is read again
- pc: a save arriving for a game whose name two games share is never written over a file here
- pc: the version a fetch replaced is still there after many more versions
- pc: an upload goes to the autosave slot with its hash and never asks to overwrite
- pc: a damaged download changes nothing
- pc: one run can be replayed by its seed
- pc: progress nobody looked at before the game was replaced goes to neither game
- pc: a clock that was wrong twice does not stop a save
- pc: a save left behind by a renamed game makes way for the one of the game that has its name
- pc: a save the server does not have as it is does not make way for another game's
- pc: on a memory card, a save makes way only when the server has it, and is kept as its own game's
- app: a save the emulator makes while a newer one arrives is left as it is, and the user chooses
- app: the same in RetroArch, where its saves are reached through a copy of their folder
- pc: what the emulator wrote since the copy was made is not written over, and is read at the next look
- pc: a look cut short leaves what was played after it, and says which
- pc: a bundled save played while a newer one was fetched stays as it was played
- pc: a first save made while the server's was fetched stays, and a file that holds nothing makes way
- pc: a save still owed to the folder is not put over what was played since
- pc: a save that is put back never goes over a file that was not seen before
- pc: an older save found where the emulator went back to never goes over the newer one
- pc: whichever folders an emulator is moved between, with older saves lying in them, the server never goes back unasked

### SAFE-2 In a conflict the user chooses
- pc: a saves folder gone back to brings its old saves up to date, and only one never sent is asked about
- pc: devices that start with different saves get a conflict, not an overwrite
- pc: a card that already holds the server's newer save is in step, not a clash
- pc: in a conflict the server's save can be taken, and this device's is kept in history
- device: s_clash
- device: s_clash_keep
- pc: a version set aside does not hide a newer save from another device
- pc: both devices played offline, and neither save is lost
- pc: a held save is a conflict once another device has saved, and an approval does not go over what was never shown
- pc: an old card taken up again gets the later save, and is not asked about
- pc: a first save is not sent beside one another device sent since the look began, whatever folder that came from
- pc: a save made while the server's is being fetched is asked about, whether it is the first here or not
- pc: this device's save does not go over one that was sent after the user was asked
- pc: a version kept only here is not restored over a save another device has sent since

### SAFE-3 A save that looks wrong is held
- pc: a save that goes back to an earlier backed-up version is held
- pc: a new game started over a save is held and never reaches the other device
- pc: normal progress is uploaded and every version is kept
- pc: playing on after a fetch is still plain progress
- pc: a save of several files where one file grew a little is plain progress
- pc: a save of several files replaced by another game's is still held
- pc: a save of several files that only lost some of them is held, and one a game wrote with fewer files is not
- pc: the same save with or without empty space at its end is no change at all
- pc: a save written without the empty space it had before is ordinary progress
- pc: a save written with empty space it did not have before is not a wiped one
- pc: two devices whose saves differ only by empty space do not clash
- pc: an old save written back without its empty space is still caught
- pc: an old save is caught without its empty space however long ago it was
- pc: a save another core could not read, and wrote its own behind, is held
- pc: a save written as text is plain progress when its values get longer
- pc: an encrypted save that changes throughout is plain progress
- pc: a readable save that turns into noise is still held
- pc: which of two text saves another came from can be told
- pc: a fresh game of the same size is flagged as rewritten
- pc: a blanked save is flagged
- pc: a sharply smaller save is flagged
- pc: tiny saves are not checked for rewriting
- pc: a first file with no data is ignored and not recorded
- pc: a first save that is mostly filler is still uploaded
- pc: a sparse save that is wiped is held
- pc: an accidental new game is held even though it is the newest file
- pc: approving a held change uploads it and keeps the old version
- pc: declining a held change keeps the previous backup and is not asked again
- pc: a decision about a save that has since changed is not applied
- pc: a new game over a small save in a large file is held
- pc: normal play on a small save in a large file is not held
- pc: a save with very little data is not judged as rewritten
- pc: an emulator that writes its old save over a fetched one is held, not sent back as progress
- pc: a new device whose emulator made an empty save receives the real one
- pc: a held new game can be sent on purpose, and then syncs like any other save
- pc: an empty save on the server is never put over a real one
- pc: a held save approved with the server away goes when it is back, and is not asked about again
- pc: a save on a card that went back to an earlier one is held
- pc: a save that goes back to one never sent is held as one that was sent is
- pc: a held save the user declined does not come back when the file goes missing
- pc: a save that is held does not come back when the file goes missing

### SAFE-4 PixelRelay never deletes a save
- pc: a save that is missing is put back as the server has it, and nothing is asked or deleted
- pc: a missing save the server has lost too is put back from the versions kept here, and sent again
- pc: a missing save is not put back while its emulator is open or the server is away
- pc: a save missing where it is played is put back there, whatever old copies other cores' folders still have
- pc: a save missing from the card is put back, and nothing is asked or deleted
- pc: an answer that is not a list is trouble, never an empty server
- pc: a missing saves folder is an error and marks nothing as deleted
- pc: a saves folder that lost every save gets them all back
- app: a saves folder that has gone is said, loses nothing, and a pass still finishes
- pc: scanning changes nothing
- pc: the save file on the device is never changed
- pc: removing a game does not make its save look deleted
- pc: a missing saves folder is an error, not an empty result
- pc: no screen offers to delete a save

### SAFE-5 An earlier save can be put back
- pc: restoring and then restoring back gives the original bytes and sync leaves them alone
- pc: a restored version survives an ordinary sync pass
- app: an earlier save kept here is put back, reaches the server, and the one it replaces can be put back too
- app: an earlier save that could not be put back says why, and is never called restored
- device: s_restore
- app: fewer earlier saves are taken one step at a time
- pc: only a handful of versions of a save are kept on the device
- pc: 2 the save that was current before a restore is still in history
- pc: 2b a current save the app had not yet looked at is kept in history by a restore
- pc: 3b a round trip with a pass in between gives the original bytes
- pc: 4 with five versions in history restoring the oldest keeps both it and the one replaced
- pc: 4b with five versions in history and a current save not yet looked at restoring the oldest keeps both
- pc: 4d the restore in 4b reports truthfully that the server has the restored save
- pc: 4c after the restore in 4b a pass settles and the replaced save is still there
- pc: a restore pins the copy it sends so it takes no place in the server's history
- pc: ordinary progress is never pinned
- pc: a restore made offline is pinned once it is finally sent
- pc: a server-only version put back is not pinned because this device never sent it before
- pc: 5 a server-only version put back survives a pass and the replaced save stays in history
- pc: 5b a server-only version put back over a full history and an unseen current save loses neither
- pc: 5c a very different server-only version put back is not held
- pc: 6 a restore while uploads fail is sent on a later pass and not pulled back
- pc: 6b a restore while the server is wholly unreachable is sent once it is back
- pc: 6c a server-only version restored while uploads fail is sent on a later pass
- pc: 7 a restore while the emulator is open changes nothing and says so
- pc: 7b a server-only restore while the emulator is open changes nothing and says so
- pc: 8 a newer save from another device after a restore is fetched and nothing is lost
- pc: 8b a newer save from another device after an unsent restore is not silently lost
- pc: 8c a restore made after another device uploaded a save this device never saw keeps that save first
- pc: 8d in the case of 8c the other device's save is at least still in the server's history
- pc: 9 restoring a version the server confirmed before is not held as going backwards
- pc: 9b playing on from a restored version is sent as plain progress
- pc: 9c restoring a version that was held and set aside sends it and stops holding it
- pc: pinning a save pins the version that holds it and nothing else
- pc: a save the server does not list is not pinned
- pc: a pin is kept while its version is current
- pc: a pin is kept while a counted copy of the same content is still there
- pc: a pin is let go once its version is the only copy and no longer current
- pc: a pin this app did not make is never touched
- pc: clearing old versions never takes one that waits for a decision or was replaced under an open emulator
- pc: a version of a card's save that only this device has can be restored, and the restore undone
- pc: a version kept only here is not restored over a save on the card that was never sent

### SAFE-6 One emulator's trouble stops no other
- pc: one save that cannot be packed does not stop the emulator's other saves
- app: an emulator whose folder is gone stops no other, whichever it is
- app: an emulator whose look goes wrong in any way stops no other, and the server is not called away
- app: an error on this device in RetroArch's part of a look stops no other emulator

### CARD-1 One game moves, the rest of the card is untouched
- pc: a game on the second card is synced from the second card
- pc: a second card that is not there does not stop the first
- pc: a game saved on one device arrives on the other's card, and its other games are untouched
- pc: a card the server returns with another game damaged is refused
- device: s_card_join
- pc: a card nothing has used yet becomes the server's card, and further games are joined onto it
- pc: a card that is neither formatted nor blank is left exactly as it is
- pc: memory card games are left alone by the file sync
- pc: progress goes back and forth, one game at a time
- pc: every game's saves are found, with their files
- pc: card files with spare bytes after each page read the same
- pc: a game's fingerprint changes only when that game's saves do
- pc: a game with no save on the card has no fingerprint, and a blank card has no games
- pc: a real card, when one is available on this machine, lists its games
- pc: a newer save arrives on the card its game is on, and the other card is not written
- pc: a save for a game on neither card goes to the first card
- pc: a game moved to the other card is not reported gone
- pc: a game on both cards is followed where it was before, and the other copy is mentioned
- pc: a card that cannot be read is not replaced, whoever asks for it
- pc: one damaged save on a card leaves the others syncing, and is itself neither sent nor replaced
- pc: a server's card of another size is not put in place of a new card
- pc: a card the server returns in another size is refused
- pc: every PS2 game is read, however many the server has
- pc: a file on a card that holds nothing is no save, for a game the server lacks
- pc: a good card of another size from the server is not put in place of the card here

### CARD-2 Saves on a card are as safe as any other
- pc: a card that lost every save at once gets them all back
- pc: the save a newer one replaces on the card is kept here first
- pc: a save missing from the card waits for the server and for the emulator to be closed
- pc: a save on a card that lost a part of itself is held
- pc: a new game started over a save is held, and the server's save can be put back
- pc: a save on a card whose game the server lacks is kept with its versions, and nothing is sent
- pc: two kinds of file of one disc are two games, and their saves on two devices never meet
- pc: a save on a card is kept here at once, also with the server away and while paused
- pc: a server save with nothing in it does not replace a real one, and a real one replaces it
- pc: of two cards the one that lost every save gets them back, and the other goes on
- pc: an earlier save is not restored over one that was never sent, and a restore that cannot be sent is undone
- pc: a save on a card that was never sent and goes missing comes back as it was played
- pc: a save gone from the card and from the server is put back from the copy kept here
- pc: the copy kept of one game's save holds that save whole and nothing of the others
- pc: a save on a card that lost a part of itself is held, and that a part is gone is said
- pc: what was played on a card after a conflict was shown is kept when the server's save is taken

### CARD-3 A card is replaced only while its emulator is closed
- pc: the card is never replaced while the emulator is running
- app: a memory card is left alone where nothing tells whether its emulator is running, and the user is told what is missing
- device: s_card_wait (armsx2)
- device: s_card_wait (nethersx2)
- pc: a card changed or opened while the server joins a save to it is not written over
- pc: a save that vanished from the card a moment ago is not put back while the card may still be in use

### STATE-1 The newest save state wins
- pc: another core's state is never put over this one's
- pc: a state is not replaced when the copy of it could not be kept
- app: a state goes as soon as the emulator is left, and one sent by another device is noticed
- pc: a state made on one device arrives on another, slot by slot
- pc: a state is left alone while it is being written or the emulator is open, and one deleted here stays deleted
- pc: a slot deleted here takes a newer state made elsewhere, and never the deleted one
- pc: a state that has not been touched is not read again
- pc: what the last look at the states found is the same when read back
- pc: state files are told from their names
- pc: a state arrives in the folder it was sent from on a device with no states yet
- pc: a device that sorts its states and has no folder for the system takes the folder the state was sent from
- pc: a state goes in the folder it was sent from, whatever this device's own states look like
- pc: a state is never put in a folder whose name could point outside the states folder
- pc: a change goes across, and when both changed the newer one wins and the older is kept once
- pc: states of two games of one size and one second stay apart
- pc: a state of a game that was replaced and comes back stays that game's
- pc: a state sent on the first look does not become the next game's
- pc: a state another game wrote over comes back with its own game
- pc: a state made while a newer one is being fetched is not written over
- pc: an older state found where the emulator went back to never goes over the newer one
- pc: an older copy put back by hand does not go up, and one made since does
- pc: whichever folders an emulator is moved between, with older states lying in them, the server never goes back
- app: a look asked for one emulator sees to its save states alone, and the other devices are told whose went
- pc: of two states the server took in the same second, the one it took last is the slot's

### STATE-2 Every emulator's save states are synced
- pc: two emulators that name their states alike keep them apart on the server
- pc: a state whose fingerprint on the server is not the file's own is still in step, and moves only when it changes
- app: every emulator's states are found from where its saves are, and sync without being asked about
- app: a state goes only to the emulator it is filed under, whatever its name looks like
- app: a state in a folder of its own for each game goes back to that folder
- app: states of two emulators for one game are told apart on its page
- app: PS2 states go by the disc's code, and those of a game the server lacks are said to be not on the server
- pc: each emulator's state names give the game and the slot
- pc: a state of another emulator goes to a second device under the name the emulator there reads
- app: a states folder given by the user is the one used, and saves never wait for it
- app: a states folder taken away again leaves the states on both sides as they are
- device: s_states_azahar
- device: s_states_held
- pc: states go between devices that name the game otherwise

### GAME-1 Games are the files in the games folders
- pc: a game in a folder that is named after no system is found by an ending only one system has
- pc: the games folder is found by what it holds
- app: a games folder added while the app is still looking for one is kept
- app: a games folder added while the app is looking for one is never lost
- app: Scan sees a game put into or taken out of a folder it already has
- pc: a playlist of discs is one game, and a games folder is found on each storage
- device: s_games
- pc: a game goes to the folder that holds its system's games, then to the common name, then to a new one
- pc: a system's folder is known however its name is written, and no name stands for two systems
- pc: a new system folder has the short name in widest use, and the app reads it back as that system
- pc: system folders are found while still empty, and only when there are no games
- app: with no games folder one is offered on each storage, the card first, and a download goes into it
- pc: every system says which files are its games, and any other file is none
- pc: a playlist and a disc sheet are read through to the first disc
- pc: a compressed disc says which game it is, as a plain one does
- pc: a compressed disc that is damaged or packed in an unknown way says nothing, and stops nothing
- app: a compressed disc's save is synced, also when an earlier version could not read it
- app: a game of several files that was cut off keeps the files that came
- app: one game file with two titles has one save, made of both
- pc: a save named srm and one named sav are the same save, on every device
- pc: folder names in any spelling are one system
- pc: games are listed by system and clutter is left out
- pc: one system's own folder can be linked by itself
- pc: roms are listed page by page with the token

### GAME-2 A game of several files is one game
- pc: a playlist is one game with every file it names, down to a disc's tracks
- pc: a disc sheet and its tracks are one game, and a file no sheet names is its own
- pc: a playlist of discs is one game, and a games folder is found on each storage
- pc: a disc's name says which disc it is, and its playlist which game it belongs to
- pc: a game's files on the server are listed by their place in its folder, and fetched one by one
- app: a game of several files is fetched whole, and is a game here only once every file has arrived
- app: a game with a folder of its own on the server is fetched as the file it is

### GAME-3 The app does not upload games
- pc: a save on a memory card whose game is here and not on the server is listed as that game's, and becomes the game's own save once it is there
- app: a save on a memory card whose game the server lacks is said to be not on the server, on the emulator's page and by Disko
- app: a save whose game is not on the server is said to be so, and never asks
- app: a save whose game the server lacks is never sent and never called synced, and no game is ever uploaded
- app: a game already on this device is tied to the server's once the server has the same file, with nothing downloaded
- app: the upload lists an earlier version left are cleared
- app: Not on server stands apart from Download and Remove, and the shoulder keys reach all three
- pc: a game is fetched into a file
- device: s_games
- pc: a file that holds nothing is no save, for a game the server lacks

### GAME-4 A download that was started is finished
- app: cancelling one game leaves the rest going, and says nothing of a failure
- app: a game that failed stays in the queue until it is tried again or cancelled
- app: a game that could not be written here says so in plain words
- pc: a file cut off on its way is gone on with from the byte it stopped at
- app: a download that was cut off goes on from where it stopped, also after a restart
- app: a game of several files that was cut off keeps the files that came
- app: cancelling a download removes what came of it, and it does not come back
- app: a download is held by Pause in the middle of it, and one asked for meanwhile waits
- app: a file that arrives other than the server lists it is not put in place, and comes when it is tried again
- app: the games card taken out during a download leaves the others waiting, not moving
- app: what could not be moved is still said after a restart, until it is tried again and goes

### GAME-5 Games are moved on purpose in one place
- app: a search on Games finds what its tab lists, a game only the server has too
- app: Games sorts by name, size and last played
- person: walk
- app: no game moves by itself, and one that is picked moves alone
- pc: a game's cover is asked for at the address the server gives, whichever way it writes it

### GAME-6 A game is removed only when the server holds the same one
- app: a game is removed only when the server holds the same file, and its save stays
- pc: a game is removed from here only when the server holds the same one to the last byte
- app: a game of several files is removed whole, and a file another game needs is left
- app: a game is never removed while the server cannot be asked
- pc: a game is not removed from here when the server's file was cut short since its last scan
- pc: nor for a zip, nor for one disc of two
- app: while one system's game is being removed, the games of the others are still known
- pc: before a game is removed from here the server's file is read anew, not from memory

### DISKO-1 Disko is the save's status light
- app: an emulator that opens with its save in place is safe, and one question to the server settles it
- app: Disko is there while the server is still being asked, and does not call the save synced before it has answered
- app: a decision stays in view while the game goes on writing its save
- app: a newer save is shown for the game it belongs to, and lands once the emulator is left
- app: with the server out of reach that is said, never that the save is synced
- app: switched off, nothing is shown, and nothing else is ever met with silence
- app: what is wrong with another game is not said over the game being played
- app: a game that is not on the server is said to be so by Disko, and never asked about
- app: two bars mean that sync is off, and the button for a newer save is called Restart and pressed once
- app: a game of a file type its emulator's saves cannot be told by is never called safe
- app: the game being played is still the one after going away and coming back, until its emulator was closed
- app: a folder is the emulator's own only once it has been seen to save there
- app: Disko is there while an emulator is open, changes without a word, and goes with it without a word
- app: Disko says a save is synced the moment it is on the server, before the rest of the look is over
- app: Disko's button opens the page of the game, also when the app is already running
- app: pushed to the edge a sliver of Disko stays, and he is there again when pulled
- app: Disko is dragged by a finger, whatever happens meanwhile
- pc: the game being played is the one read by itself, or the one that saved
- pc: only games the open emulator can play say which one it is playing
- pc: when a save last synced is when it did, not when it was first seen
- device: s_disko
- app: Restart fetches for its emulator alone and ahead of a look at everything, its save states too
- app: a game is not called synced while a newer save state waits on the server for its emulator to be closed
- pc: an app that comes up on a second screen has not taken the place of an emulator still shown on the first
- app: touched at the edge Disko comes out at once and stays out, and the strip there is large enough for a finger
- app: pressed with nothing to do, Disko offers to sync now, and a press looks at that emulator's saves

### DISKO-2 Nothing else is put over other apps
- app: a save that goes is an arrow up, and is called synced only once it is
- app: while a look is still going the arrow stays, and nothing is called synced
- app: a save that comes is an arrow down
- app: a save of another emulator that arrives does not say which game is being played
- app: a save that cannot go for want of a connection is waiting, never called synced
- app: with no emulator open nothing is put over the screen, whatever moved or needs a decision
- app: where the app may not appear over others, what needs the user is Android's own message, once
- app: a save that needs a decision is in the notification
- app: an emulator that starts syncing is said once, and not again at its next save
- app: an emulator that starts syncing is written in Activity

### DISKO-3 Inside the app he helps, and is not needed
- pc: Disko is in the bar of every page, and nowhere else on it
- pc: what Disko says in the bar is made to fit it, never cut off
- person: walk

### SCREEN-1 A newcomer understands every page
- person: walk
- app: every emulator's page holds exactly the games played in it, and home every one of them, for libraries of every shape

### SCREEN-2 Every page says the same, and it is so now
- app: as the app opens, an emulator's card has no mark until the games here have been read, and then the right one
- pc: a page says it has no games only once the games have been read
- pc: the Saves page and the home screen agree about an added emulator
- pc: what a screen reads of a save does not change while it is being read
- pc: a save that was downloaded is as old as it was on the server
- pc: a state that was downloaded is as old as it was on the server
- app: a game's page finds a game just added to the server, and one removed outside the app
- app: a game that has arrived is here at once, while others still come
- app: a game's page stays with its game when it is fetched or removed, whatever the file is called
- app: a game is shown under the emulator it was last played in, by a save or a save state
- pc: a save state that arrived is as old as when it was made
- pc: a save that is gone together with its game stays away, and comes back with it
- pc: a save gone from a memory card together with its game stays away, and comes back with it
- app: an emulator's settings page says of its saves what its card says
- app: the notification says what is known, and never that all is in sync
- pc: every combination is covered
- app: the home page's line is one of four: checking, moving, synced, or the one reason it cannot go on
- pc: a save found on the device is as old as its file, not as new as the app's first look at it

### SCREEN-3 One mark says how a save stands
- app: a game whose save cannot be told from its copies is not marked synced for its save states
- app: an emulator's mark is the worst of its games
- app: a game's card and its emulator's card never disagree on what needs the user
- app: every mark has a shape and a colour of its own, and is read easily on its card
- app: a game played on save states alone carries a mark as well
- pc: a mark stands before the line under the name, never on the picture
- pc: an emulator not added is offered and never asks for the user
- pc: Unlock is asked of an added emulator exactly when its saves are locked away
- app: an emulator whose folder cannot be reached is not called synced anywhere, and is again once it is back
- app: a game's card and page say where it is - the storage by an icon, the folder in words, and two of one title by their folders

### SCREEN-4 Plain words, few of them
- pc: every button is one word
- pc: every button in the app is one word
- pc: the word core is never shown
- pc: no label or button is slang
- pc: nothing outside Disko's speech is worded as talk
- pc: a page's name is never replaced by what Disko says
- pc: one action has one word on every button
- app: a choice between two devices names the other one
- pc: no screen has a sentence longer than a glance, and a decision has none
- pc: a game is uploaded or downloaded, never sent, and no label says your server
- app: an error is said in the app's words, whatever the system calls it
- app: what a press will forget or let go is said before the press that does it, and what stays is said first

### SCREEN-5 Every page has the same frame
- pc: a game's page has the same parts for every game
- pc: a decision stands above the history on a game's page
- app: a game's history has every save and state, on this device and on the server, whoever sent it
- app: a game's page shows the saves of the emulator it was opened from, and none of another emulator's
- app: a game saved in another emulator as well says so in one line, and nothing of it can be restored from here
- app: a game opened from an emulator's search opens that emulator's page for it
- app: a save is called what its emulator called it, not what it was packed as
- app: a save in a game's history is said to be from the device that sent it
- app: a save keeps its device's name when the server drops its first copy
- person: walk
- pc: every inner page has the one bar, with no list down the side and no second row of controls
- app: the letters along the foot lead to the page that holds them
- app: LB and RB go one tab to the side and stop at the last
- app: the tabs are in the middle of the bar, and move aside before the page's name is cut
- pc: LB and RB move between the tabs of an emulator's page, and are shown beside them
- pc: the status page is one slim bar with the five sections, and pages of cards under it
- pc: Android's own bars are hidden while the app is open
- app: three buttons in the bar never reach RB, on any width
- app: the status page has one tile per emulator the app can look after, those that need the user first
- app: a card keeps its place on the home page unless it needs the user
- app: a tile says all synced only when everything of that emulator is in sync and its folder is trusted
- app: an emulator's page is what needs the user, then its saves, a save whose game is not on the server among them
- app: Played is what needs the user, then the last played first, a game with only a save state among them
- app: under a game's name stand its system and when it was last saved
- pc: a line about a save is its game and one or two words
- pc: what went wrong with a save is a problem, and says why without sizes or times
- pc: games that move are told apart from saves
- app: a save state that moved is a line of its game, and a save that arrived is said once
- pc: a line about an emulator or the server is no game, and only a failure is a problem
- app: Activity is by day, and the same thing on end is one line
- app: the devices are those that sent a save, each with its last
- app: a save state's history says which device made it, as a save's does
- app: a memory card save on the server is never said to be RetroArch's
- app: the five sections stay ready side by side, and only the one shown answers Back

### SCREEN-6 One look
- pc: panels have no outline except around what the controller is on
- pc: every button is flat with round corners
- pc: a button stands out from the panel under it, in the dark theme and the light one
- pc: emulators and games are drawn by the same card
- pc: every page is drawn at the one scale, in the same few sizes of text
- app: a card is the largest of which three rows fit, on a square and on a wide screen
- app: what is round the cards is one fixed step larger than they are, and the cards keep their size and three rows
- pc: the page behind everything is a plain colour and its glow, with no lines across it
- pc: every page stands on the same background, setup too, with no light of its own
- person: walk

### SCREEN-7 A controller is enough
- device: s_controller
- app: Settings opens on a short page of its parts, each with one line on how it stands, and the Games page says what each tab is for

### PROJECT-1 Private things stay private
- pc: a changed server copy is a conflict, and errors never contain the token
- pc: nothing private is in the files that are published

### PROJECT-2 The game organizer never guesses
- pc: the game organizer sorts a mixed pile by what is in the files
- pc: the game organizer is not misled by a file's name
- pc: the game organizer keeps the files of one game together
- pc: the game organizer leaves and lists what it cannot tell or already has
- pc: the game organizer knows a game that is there by its files, never by its name
- pc: the game organizer asks for a yes in a few lines, however many games there are
- pc: the game organizer says what to put right before anything moves
- pc: the game organizer keeps a 3DS game's updates and DLC with it
- pc: the game organizer says where RomM is once the games are there
- pc: the game organizer moves nothing in a preview, and undoes a run
- pc: the game organizer never undoes a copy that is the last there is
- pc: the game organizer goes on after a copy that was cut off
- pc: the game organizer looks through every folder that was chosen
- pc: the game organizer keeps the way back when a later run moves nothing
- pc: the game organizer knows a game that RomM has with its update, and one it has only some of

### PROJECT-3 What is promised was tested
- pc: every test says which requirement it protects, and every requirement has its checks
- server: pairing, a game, its saves and its save states work with a real server
- app: pages that no screen opens any more are not in the app
