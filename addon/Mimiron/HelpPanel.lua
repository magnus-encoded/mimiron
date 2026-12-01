-- Static vocabulary and visibility booleans only. Never read edit-box contents.
BINDING_HEADER_MIMIRON = "Mimiron"
BINDING_NAME_MIMIRON_HELP = "Toggle Mimiron help"
local panel = CreateFrame("Frame", "MimironHelpFrame", UIParent)
panel:SetSize(1000, 620)
panel:SetPoint("CENTER")
panel:SetFrameStrata("DIALOG")
local background = panel:CreateTexture(nil, "BACKGROUND")
background:SetAllPoints()
background:SetTexture(0.02, 0.02, 0.04, 0.96)
local title = panel:CreateFontString(nil, "OVERLAY")
title:SetFont(STANDARD_TEXT_FONT, 30, "OUTLINE")
title:SetPoint("TOPLEFT", 24, -18)
local lines = {}
for i = 1, 5 do
    local line = panel:CreateFontString(nil, "OVERLAY")
    line:SetFont(STANDARD_TEXT_FONT, 24, "OUTLINE")
    line:SetPoint("TOPLEFT", 24, -65 - (i - 1) * 96)
    line:SetWidth(950)
    line:SetJustifyH("LEFT")
    lines[i] = line
end
local footer = panel:CreateFontString(nil, "OVERLAY")
footer:SetFont(STANDARD_TEXT_FONT, 22, "OUTLINE")
footer:SetPoint("BOTTOMLEFT", 24, 20)
footer:SetText("Left/Right or D-pad: pages  |  Help binding / mimiron help: close  |  Escape: close")
local page, rows = 1, {}
local function shown(frame) return frame and frame.IsShown and frame:IsShown() or false end
local function activeGroups()
    local chat = ChatEdit_GetActiveWindow and ChatEdit_GetActiveWindow()
    return {voice = not shown(chat), channels = true, modes = true,
        draft = shown(chat), mail = shown(MailFrame), trade = shown(TradeFrame),
        merchant = shown(MerchantFrame), ["stack-split"] = shown(StackSplitFrame),
        auction = shown(AuctionHouseFrame) or shown(AuctionFrame)}
end
local function draw()
    local active = activeGroups()
    rows = {}
    -- Applicable groups come first; all groups remain available on later pages.
    for _, applies in ipairs({true, false}) do
        for _, row in ipairs(MimironHelpRows) do
            if (active[row[1]] == true) == applies then rows[#rows + 1] = row end
        end
    end
    local pages = math.max(1, math.ceil(#rows / #lines))
    page = (page - 1) % pages + 1
    title:SetText("Mimiron help  " .. page .. "/" .. pages .. "  |  Gold groups apply now")
    for i, line in ipairs(lines) do
        local row = rows[(page - 1) * #lines + i]
        if row then
            line:SetText("[" .. row[1] .. "] " .. row[2] .. "\n" .. row[3])
            if active[row[1]] then line:SetTextColor(1, 0.82, 0.2)
            else line:SetTextColor(0.8, 0.8, 0.8) end
        else line:SetText("") end
    end
end
local function navigate(key)
    if key == "ESCAPE" or key == "PADBACK" then panel:Hide()
    elseif key == "RIGHT" or key == "DOWN" or key == "PADDRIGHT" or key == "PADDDOWN" then
        page = page + 1; draw()
    elseif key == "LEFT" or key == "UP" or key == "PADDLEFT" or key == "PADDUP" then
        page = page - 1; draw()
    end
end
panel:EnableKeyboard(true)
panel:SetScript("OnKeyDown", function(_, key)
    -- Let the player's help binding reach Bindings.xml as well.
    local binding = GetBindingAction and GetBindingAction(key)
    if panel.SetPropagateKeyboardInput then
        panel:SetPropagateKeyboardInput(binding == "MIMIRON_HELP")
    end
    navigate(key)
end)
if panel.EnableGamePadButton then
    panel:EnableGamePadButton(true)
    panel:SetScript("OnGamePadButtonDown", function(_, key) navigate(key) end)
end
panel:SetScript("OnShow", function() page = 1; draw() end)
local elapsed = 0
panel:SetScript("OnUpdate", function(_, dt)
    elapsed = elapsed + dt
    if elapsed >= 0.25 then elapsed = 0; draw() end
end)
tinsert(UISpecialFrames, "MimironHelpFrame")
panel:Hide()
MimironHelp = {toggle = function()
    if panel:IsShown() then panel:Hide() else panel:Show() end
end}
