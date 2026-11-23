-- Run only on the test machine.
local frames, hooks, messages = {}, {}, {}
local enumerations, now = 0, 100
local focused
function GetTime() return now end
local function focus(box)
    local old = focused
    focused = box
    if old and old.scripts.OnEditFocusLost then old.scripts.OnEditFocusLost(old) end
    if box and box.scripts.OnEditFocusGained then box.scripts.OnEditFocusGained(box) end
end
MimironFill = {}
DEFAULT_CHAT_FRAME = { AddMessage = function(_, text) messages[#messages + 1] = text end }
function EnumerateFrames(previous)
    enumerations = enumerations + 1
    if not previous then return frames[1] end
    for i, frame in ipairs(frames) do if frame == previous then return frames[i + 1] end end
end
function hooksecurefunc(name, fn) hooks[name] = fn end
function CreateFrame(kind, name)
    local box = { scripts = {}, shown = true, writes = 0 }
    function box:IsObjectType(t) return kind == t end
    function box:GetName() return name end
    function box:HookScript(event, fn) self.scripts[event] = fn end
    function box:HasFocus() return focused == self end
    function box:IsShown() return self.shown end
    function box:SetText(text) self.text = text; self.writes = self.writes + 1 end
    function box:RegisterEvent() end
    function box:SetScript(event, fn) self.scripts[event] = fn end
    frames[#frames + 1] = box
    return box
end
local subject = CreateFrame("EditBox", "SendMailSubjectEditBox")
local chat = CreateFrame("EditBox", "ChatFrame1EditBox")
dofile("addon/Mimiron/Fill.lua")
assert(not MimironFill.focused("secret"))
focus(chat)
assert(not MimironFill.focused("chat only"))
focus(subject)
assert(not MimironFill.focused("before chat"))
focus(chat)
assert(not subject:HasFocus())
assert(MimironFill.focused("hello") and subject.text == "hello")
assert(chat.writes == 0)
now = 130
assert(MimironFill.focused("at boundary"))
now = 130.01
assert(not MimironFill.focused("expired"))
assert(subject.text == "at boundary")
focus(subject)
focus(chat)
subject.shown = false
assert(not MimironFill.focused("hidden"))
subject.shown = true
focus(subject)
focus(nil)
now = now + 31
focus(chat)
assert(not MimironFill.focused("late chat"))
local beforeCreation = enumerations
local dynamic = CreateFrame("EditBox")
assert(enumerations == beforeCreation, "creation must not enumerate")
focus(dynamic)
focus(chat)
assert(MimironFill.focused("private words") and dynamic.text == "private words")
assert(not MimironFill.focused("hello\n/run nope"))
local money = CreateFrame("Frame", "MoneyInput")
money.gold = CreateFrame("EditBox", "MoneyInputGold")
money.silver = CreateFrame("EditBox", "MoneyInputSilver")
money.copper = CreateFrame("EditBox", "MoneyInputCopper")
for _, box in ipairs({money.gold, money.silver, money.copper}) do
    function box:GetParent() return money end
    focus(box)
    focus(chat)
    assert(MimironFill.focused("25 gold 30 silver 0 copper"))
    assert(money.gold.text == "25" and money.silver.text == "30" and money.copper.text == "0")
end
focus(subject)
focus(chat)
assert(not MimironFill.focused("25 gold 30 silver 0 copper"))
for _, message in ipairs(messages) do
    assert(message == "Mimiron: text box filled." or message == "Mimiron: no focused text box here."
        or message == "Mimiron: no focused money box here.")
end
print("ok focused fill")
