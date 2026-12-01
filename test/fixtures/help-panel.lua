-- CI only: visibility, paging, state highlighting, Escape, own key binding, no keyboard capture,
-- and no content reads.
local frames, texts, all = {}, {}, {}
local function object()
    local o = {scripts = {}, visible = true}
    setmetatable(o, {__index = function(_, key)
        if key == "GetText" then error("help must never read content") end
        if key == "EnableKeyboard" or key == "SetPropagateKeyboardInput" then return nil end
        return function() end
    end})
    function o:SetScript(key, fn) self.scripts[key] = fn end
    function o:IsShown() return self.visible end
    function o:Hide() self.visible = false end
    function o:Show() self.visible = true; if self.scripts.OnShow then self.scripts.OnShow() end end
    function o:SetText(text) self.text = text end
    function o:SetTextColor(r, g, b) self.color = {r, g, b} end
    function o:SetColorTexture(r, g, b, a) self.colored = {r, g, b, a} end
    function o:CreateTexture() return object() end
    function o:CreateFontString() local t = object(); texts[#texts + 1] = t; return t end
    all[#all + 1] = o
    return o
end
function CreateFrame(_, name) local o = object(); if name then frames[name] = o end; return o end
UIParent, UISpecialFrames, STANDARD_TEXT_FONT = {}, {}, "font"
tinsert = table.insert
local combat, overrides = false, {}
function InCombatLockdown() return combat end
function SetOverrideBindingClick(owner, priority, key, name)
    overrides[#overrides + 1] = {owner, priority, key, name}
end
local chat = object(); chat:Hide()
function ChatEdit_GetActiveWindow() return chat end
MailFrame = object()
MimironHelpKey = "CTRL-SHIFT-F12"
MimironHelpRows = {{"mail", "mail <field> <value>: subject"},
                   {"draft", "A: Send draft"}, {"voice", "mimiron help: toggle"}}
dofile("addon/Mimiron/HelpPanel.lua")
local panel = frames.MimironHelpFrame
assert(not panel:IsShown(), "must not open automatically")
assert(panel.EnableKeyboard == nil and panel.SetPropagateKeyboardInput == nil)
assert(panel.scripts.OnKeyDown == nil, "the keyboard stays with the game")
MimironHelp.toggle()
assert(panel:IsShown())
assert(string.find(texts[2].text, "mail", 1, true), "mail is applicable first")
assert(texts[2].color[2] == 0.82)
chat:Show()
panel.scripts.OnUpdate(panel, 0.3)
assert(string.find(texts[3].text, "A: Send", 1, true))
for i = 1, 20 do MimironHelpRows[#MimironHelpRows + 1] = {"voice", "phrase " .. i} end
panel.scripts.OnGamePadButtonDown(panel, "PADDRIGHT")
assert(string.find(texts[1].text, "2/", 1, true), "pad advances page")
panel.scripts.OnGamePadButtonDown(panel, "PADDLEFT")
assert(string.find(texts[1].text, "1/", 1, true), "pad goes back")
chat:Hide(); MailFrame:Hide()
for _, entry in ipairs({{"trade", "TradeFrame"}, {"merchant", "MerchantFrame"},
                         {"auction", "AuctionHouseFrame"}, {"stack-split", "StackSplitFrame"}}) do
    _G[entry[2]] = object()
    MimironHelpRows = {{entry[1], "field <value>: Fill one field"}}
    panel.scripts.OnUpdate(panel, 0.3)
    assert(texts[2].color[2] == 0.82, entry[1] .. " highlighted")
    _G[entry[2]]:Hide()
end
MimironHelp.toggle(); assert(not panel:IsShown())
MimironHelp.toggle(); panel.scripts.OnGamePadButtonDown(panel, "PADBACK")
assert(not panel:IsShown())
assert(UISpecialFrames[1] == "MimironHelpFrame")

-- Voice works with no key binding menu: the add-on binds its own key to the help button.
local button = frames.MimironHelpButton
assert(button, "help button exists")
button.scripts.OnClick()
assert(panel:IsShown(), "the button toggles help")
button.scripts.OnClick()
assert(not panel:IsShown())
local events
for _, o in ipairs(all) do if o.scripts.OnEvent then events = o end end
assert(events, "an event frame binds the key")
events.scripts.OnEvent(events, "PLAYER_LOGIN")
assert(#overrides == 1 and overrides[1][3] == "CTRL-SHIFT-F12" and overrides[1][4] == "MimironHelpButton")
assert(overrides[1][2] == false, "not a priority binding")
combat = true
events.scripts.OnEvent(events, "PLAYER_REGEN_ENABLED")
assert(#overrides == 1, "never in combat")
combat = false
events.scripts.OnEvent(events, "PLAYER_REGEN_ENABLED")
assert(#overrides == 2)
