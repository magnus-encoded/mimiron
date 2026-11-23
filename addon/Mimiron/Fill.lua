-- One A-confirmed /mimiron fill writes one field. No submit, click or content logging.
-- Remember focus events, not field contents; opening the command chat must not replace
-- the destination. Hooks cover existing boxes and boxes created by later-loaded add-ons.
local lastBox
local watched = setmetatable({}, { __mode = "k" })

local function isChat(box)
    local name = box.GetName and box:GetName()
    return (name and string.match(name, "^ChatFrame%d+EditBox$"))
        or (ChatEdit_GetActiveWindow and box == ChatEdit_GetActiveWindow())
end

local function remember(box)
    if not isChat(box) then lastBox = box end
end

local function watch(box)
    if not (box and box.IsObjectType and box:IsObjectType("EditBox")) or watched[box] then return end
    watched[box] = true
    box:HookScript("OnEditFocusGained", remember)
    if box.HasFocus and box:HasFocus() then remember(box) end
end

local function discover()
    local frame = EnumerateFrames()
    while frame do
        watch(frame)
        frame = EnumerateFrames(frame)
    end
end

local events = CreateFrame("Frame")
events:RegisterEvent("PLAYER_LOGIN")
events:RegisterEvent("ADDON_LOADED")
events:SetScript("OnEvent", discover)
-- A post-hook can enumerate the newly created frame, including anonymous boxes.
hooksecurefunc("CreateFrame", discover)
discover()

function MimironFill.focused(words)
    local box = lastBox
    if not (box and not isChat(box) and box:IsShown() and box.SetText)
        or type(words) ~= "string" or words == "" or string.find(words, "[\r\n]") then
        DEFAULT_CHAT_FRAME:AddMessage("Mimiron: no focused text box here.")
        return false
    end
    box:SetText(words)
    DEFAULT_CHAT_FRAME:AddMessage("Mimiron: text box filled.")
    return true
end
