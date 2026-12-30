-- Run only on the test machine.
local methods = {}
function methods:GetText() return self.text end
function methods:SetText(text) self.text = text end
function methods:HookScript(event, fn)
    local old = self.scripts[event]
    self.scripts[event] = function(...) if old then old(...) end fn(...) end
end
function methods:Escape(keepShown)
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
-- A send is read by Blizzard before the box closes, so closing empty cannot lose or send anything.
print("ok chat cancel")
