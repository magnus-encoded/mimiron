-- Run only on the test machine.
local methods = {}
local pending = {}
C_Timer = { After = function(_, fn) pending[#pending + 1] = fn end }
local onUpdate
function CreateFrame() return { SetScript = function(_, event, fn) if event == "OnUpdate" then onUpdate = fn end end } end
local function tick(n, dt) for _ = 1, n do onUpdate(nil, dt or 0.25) end end
local function flush() local run = pending; pending = {}; for _, fn in ipairs(run) do fn() end end
function methods:IsShown() return self.shown ~= false end
function methods:HasFocus() return self.focused == true end
function methods:LoseFocus()
    self.focused = false
    if self.scripts.OnEditFocusLost then self.scripts.OnEditFocusLost(self) end
end
function methods:GetText() return self.text end
function methods:SetText(text) self.text = text end
function methods:HookScript(event, fn)
    local old = self.scripts[event]
    self.scripts[event] = function(...) if old then old(...) end fn(...) end
end
function methods:Escape()
    -- Blizzard's handler runs first; in "im" style the box stays shown, so OnHide never fires.
    if self.scripts.OnEscapePressed then self.scripts.OnEscapePressed(self) end
end
function methods:Hide()
    self.shown = false
    if self.scripts.OnHide then self.scripts.OnHide(self) end
end
local function box(name)
    local b = setmetatable({ text = "", shown = true, scripts = {} }, { __index = methods })
    _G[name] = b
    return b
end
NUM_CHAT_WINDOWS = 2
local one, two = box("ChatFrame1EditBox"), box("ChatFrame2EditBox")
local ownHandlerRan = false
one.scripts.OnHide = function() ownHandlerRan = true end
dofile("addon/Mimiron/ChatCancel.lua")
-- Escape that closes the box without Blizzard clearing it (the stale draft of issue 26).
one:SetText("/g hello")
one:Hide()
assert(one.text == "", "a closed chat box must be empty")
assert(ownHandlerRan, "Blizzard's own OnHide script must still run")
two:SetText("/p second")
two:Hide()
assert(two.text == "")
-- Escape on a box that stays shown (im style: faded, unfocused, text kept): emptied, still shown.
one.shown = true
one:SetText("/g draft")
one:Escape()
assert(one.text == "" and one.shown ~= false, "Escape must empty a box that stays shown")
-- A box that closes already empty is not written to.
local writes = 0
local plain = methods.SetText
function two:SetText(t) writes = writes + 1; plain(self, t) end
two:Hide()
assert(writes == 0, "no write when there is nothing to clear")
-- Focus lost with the box left shown and the text kept (native Back): emptied a frame later.
one.shown = true
one.focused = true
one:SetText("/g back")
one:LoseFocus()
assert(one.text == "/g back", "nothing is written inside the focus-lost call itself")
flush()
assert(one.text == "" and one.shown, "a shown box that lost focus is emptied")
-- Focus handed straight back in the same frame (clicking between boxes): the draft stays.
one:SetText("/g keep")
one:LoseFocus()
one.focused = true
flush()
assert(one.text == "/g keep", "a box that regained focus keeps its text")
one:SetText("")
-- No OnEditFocusLost at all (the client may not fire it): a shown box with text and no focus is emptied
-- after three draws in a row, not before.
one.shown = true
one.focused = false
one:SetText("/g stale")
tick(2)
assert(one.text == "/g stale", "two draws are not enough")
tick(1)
assert(one.text == "" and one.shown, "three unfocused draws empty a shown box")
-- Focus in between restarts the count.
one:SetText("/g typing")
tick(2)
one.focused = true
tick(1)
one.focused = false
tick(2)
assert(one.text == "/g typing", "a draw with focus restarts the count")
tick(1)
assert(one.text == "", "three fresh unfocused draws empty it")
-- A box with focus is never emptied, however long it sits; a hidden box is left alone.
one.focused = true
one:SetText("/g held")
tick(10)
assert(one.text == "/g held", "a focused box keeps its text")
one.focused = false
one.shown = false
tick(5)
assert(one.text == "/g held", "the poll leaves a hidden box alone (OnHide handles it)")
one:SetText("")
one.shown = true
-- dt accumulation: frames shorter than 0.25 s only poll once they add up (0.125 s is exact in binary).
-- Polling every frame would empty the box after 3 frames; it takes 6 frames of 0.125 s (3 polls).
one.focused = false
one:SetText("/g slow")
tick(5, 0.125)
assert(one.text == "/g slow", "frames shorter than 0.25 s do not each poll")
tick(1, 0.125)
assert(one.text == "", "the third accumulated draw empties it")
-- Hide in the middle of the count: the count restarts after show.
one:SetText("/g mid")
tick(2)
one:Hide()
one.shown = true
one:SetText("/g mid")
tick(1)
assert(one.text == "/g mid", "two draws, hide, show, one draw must not empty")
tick(2)
assert(one.text == "", "three fresh draws after the show empty it")
-- A send is read by Blizzard before the box closes, so closing empty cannot lose or send anything.
print("ok chat cancel")
