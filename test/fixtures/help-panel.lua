-- CI only: visibility, paging, state highlighting, Escape, and no content reads.
local frames, texts = {}, {}
local function object()
    local o = {scripts = {}, visible = true}
    setmetatable(o, {__index = function(_, key)
        if key == "GetText" then error("help must never read content") end
        return function() end
    end})
    function o:SetScript(key, fn) self.scripts[key] = fn end
    function o:IsShown() return self.visible end
    function o:Hide() self.visible = false end
    function o:Show() self.visible = true; if self.scripts.OnShow then self.scripts.OnShow() end end
    function o:SetText(text) self.text = text end
    function o:SetTextColor(r, g, b) self.color = {r, g, b} end
    function o:CreateTexture() return object() end
    function o:CreateFontString() local t = object(); texts[#texts + 1] = t; return t end
    return o
end
function CreateFrame(_, name) local o = object(); if name then frames[name] = o end; return o end
UIParent, UISpecialFrames, STANDARD_TEXT_FONT = {}, {}, "font"
tinsert = table.insert
local chat = object(); chat:Hide()
function ChatEdit_GetActiveWindow() return chat end
function GetBindingAction() return "" end
MailFrame = object()
MimironHelpRows = {{"mail", "mail subject <value>", "Fill one field"},
                   {"draft", "south", "Send draft"}, {"voice", "mimiron help", "Toggle"}}
dofile("addon/Mimiron/HelpPanel.lua")
local panel = frames.MimironHelpFrame
assert(not panel:IsShown(), "must not open automatically")
MimironHelp.toggle()
assert(panel:IsShown())
assert(string.find(texts[2].text, "mail", 1, true), "mail is applicable first")
assert(texts[2].color[2] == 0.82)
chat:Show()
panel.scripts.OnUpdate(panel, 0.3)
assert(string.find(texts[3].text, "draft", 1, true))
for i = 1, 9 do MimironHelpRows[#MimironHelpRows + 1] = {"voice", "phrase " .. i, "Action"} end
panel.scripts.OnKeyDown(panel, "RIGHT")
assert(string.find(texts[1].text, "2/3", 1, true), "keyboard advances page")
panel.scripts.OnGamePadButtonDown(panel, "PADDLEFT")
assert(string.find(texts[1].text, "1/3", 1, true), "controller goes back")
chat:Hide(); MailFrame:Hide()
for _, entry in ipairs({{"trade", "TradeFrame"}, {"merchant", "MerchantFrame"},
                         {"auction", "AuctionHouseFrame"}, {"stack-split", "StackSplitFrame"}}) do
    _G[entry[2]] = object()
    MimironHelpRows = {{entry[1], "field <value>", "Fill one field"}}
    panel.scripts.OnUpdate(panel, 0.3)
    assert(texts[2].color[2] == 0.82, entry[1] .. " highlighted")
    _G[entry[2]]:Hide()
end
MimironHelp.toggle(); assert(not panel:IsShown())
MimironHelp.toggle(); panel.scripts.OnKeyDown(panel, "ESCAPE")
assert(not panel:IsShown())
assert(UISpecialFrames[1] == "MimironHelpFrame")
