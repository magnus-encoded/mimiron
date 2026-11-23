-- Run on the test machine: lua5.1 test/fixtures/focused-fill.lua
local frames, hooks, messages = {}, {}, {}
local enumerations = 0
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
    function box:HasFocus() return false end
    function box:IsShown() return self.shown end
    function box:SetText(text) self.text = text; self.writes = self.writes + 1 end
    function box:RegisterEvent() end
    function box:SetScript(event, fn) self.scripts[event] = fn end
    frames[#frames + 1] = box
    if hooks.CreateFrame then hooks.CreateFrame() end
    return box
end
local subject = CreateFrame("EditBox", "SendMailSubjectEditBox")
dofile("addon/Mimiron/Fill.lua")
assert(not MimironFill.focused("secret"))
subject.scripts.OnEditFocusGained(subject)
local chat = CreateFrame("EditBox", "ChatFrame1EditBox")
chat.scripts.OnEditFocusGained(chat)
assert(MimironFill.focused("hello") and subject.text == "hello" and subject.writes == 1)
assert(chat.writes == 0)
local beforeCreation = enumerations
local dynamic = CreateFrame("EditBox")
assert(enumerations == beforeCreation, "creation must not enumerate existing frames")
assert(dynamic.scripts.OnEditFocusGained, "anonymous boxes must be watched")
dynamic.scripts.OnEditFocusGained(dynamic)
assert(MimironFill.focused("private words") and dynamic.text == "private words")
dynamic.shown = false
assert(not MimironFill.focused("hidden"))
assert(subject.writes == 1)
dynamic.shown = true
assert(not MimironFill.focused("hello\n/run nope"))
for _, message in ipairs(messages) do
    assert(message == "Mimiron: text box filled." or message == "Mimiron: no focused text box here.")
end
print("ok focused fill")
local money = CreateFrame("Frame", "MoneyInput")
money.gold = CreateFrame("EditBox", "MoneyInputGold")
money.silver = CreateFrame("EditBox", "MoneyInputSilver")
money.copper = CreateFrame("EditBox", "MoneyInputCopper")
for _, box in ipairs({money.gold, money.silver, money.copper}) do
    function box:GetParent() return money end
    box.scripts.OnEditFocusGained(box)
    assert(MimironFill.focused("25 gold 30 silver 0 copper"))
    assert(money.gold.text == "25" and money.silver.text == "30" and money.copper.text == "0")
end
subject.scripts.OnEditFocusGained(subject)
assert(not MimironFill.focused("25 gold 30 silver 0 copper"))
assert(subject.writes == 1)
