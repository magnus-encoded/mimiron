# Mimiron

Mimiron is the tehuti plugin that lets you play World of Warcraft Forever from the couch, with a gamepad and voice.

## Language

**Mimiron**:
The tehuti plugin for things only WoW Forever needs: chat channels, keybindings and WoW's text boxes.
_Avoid_: the WoW addon, the bot

**tehuti**:
The compositor that provides the gamepad, voice, push-to-talk, mouse mode and on-screen keyboard to any app.
_Avoid_: the host

**Keyboard-free**:
WoW Forever can be played end to end without a physical keyboard or mouse. A rare screen may use tehuti's on-screen keyboard.
_Avoid_: no keyboard ever, controller-only

**Draft**:
A chat message being composed in WoW's chat box. Only the player's A press sends it.
_Avoid_: message buffer

**Binding**:
A pad button mapped to a WoW action. You can assign one by voice, but only pressing the button triggers the action.
_Avoid_: voice cast, macro

**Mode**:
What Mimiron does with what the player says: a chat channel (say, party, guild, whisper and so on) or auction mode. Modes are sticky, like vim modes: one stays until the player picks another or the situation changes. Joining a party makes party the default, a raid raid, a battleground battleground, and leaving falls back to say. The auction house opening switches to auction mode, and closing it restores the mode before. A mode is Mimiron's own state and never sends game input.
_Avoid_: state, context (tehuti's word for an app's pad and voice setup)

**Guild names**:
Guild member names the add-on saves only after the player turns on `/mimiron guildnames`, so dictation can recognise them. Off by default.
_Avoid_: roster scraping

**Game link**:
The state the add-on shares with Mimiron: a strip of colour cells in the corner that tehuti reads (party names, combat and chat flags, the group type and whether the auction house is open). Data too big for the strip goes to the add-on's saved file, and Mimiron types `/reload` when it's safe so the game writes it. State sync only, never gameplay.
_Avoid_: pixel bot, screen reading
