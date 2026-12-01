-- Static vocabulary and visibility booleans only. Never read edit-box contents.
local panel = CreateFrame("Frame", "MimironHelpFrame", UIParent)
panel:SetSize(1000, 620)
panel:SetPoint("CENTER")
panel:SetFrameStrata("DIALOG")
local background = panel:CreateTexture(nil, "BACKGROUND")
background:SetAllPoints()
if background.SetColorTexture then
    background:SetColorTexture(0.02, 0.02, 0.04, 0.96)
else
    background:SetTexture(0.02, 0.02, 0.04, 0.96)
end
local title = panel:CreateFontString(nil, "OVERLAY")
title:SetFont(STANDARD_TEXT_FONT, 30, "OUTLINE")
title:SetPoint("TOPLEFT", 24, -18)
local lines = {}
for i = 1, 7 do
    local line = panel:CreateFontString(nil, "OVERLAY")
    line:SetFont(STANDARD_TEXT_FONT, 22, "OUTLINE")
    line:SetPoint("TOPLEFT", 24, -65 - (i - 1) * 68)
    line:SetWidth(950)
    line:SetHeight(64)
    line:SetJustifyH("LEFT")
    line:SetJustifyV("TOP")
    if line.SetMaxLines then line:SetMaxLines(2) end
    lines[i] = line
end
local footer = panel:CreateFontString(nil, "OVERLAY")
footer:SetFont(STANDARD_TEXT_FONT, 22, "OUTLINE")
footer:SetPoint("BOTTOMLEFT", 24, 20)
footer:SetText("D-pad left/right: pages  |  say mimiron help: close  |  Escape: close")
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
    title:SetText("Mimiron help  " .. page .. "/" .. pages .. "  |  Gold lines apply now")
    for i, line in ipairs(lines) do
        local row = rows[(page - 1) * #lines + i]
        if row then
            line:SetText("[" .. row[1] .. "] " .. row[2])
            if active[row[1]] then line:SetTextColor(1, 0.82, 0.2)
            else line:SetTextColor(0.8, 0.8, 0.8) end
        else line:SetText("") end
    end
end
-- Pad only: the keyboard is left alone so the player can still move.
local function navigate(key)
    if key == "PADBACK" then panel:Hide()
    elseif key == "PADDRIGHT" or key == "PADDDOWN" then
        page = page + 1; draw()
    elseif key == "PADDLEFT" or key == "PADDUP" then
        page = page - 1; draw()
    end
end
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

-- Voice works out of the box: the voice command presses this key, which clicks the button.
local button = CreateFrame("Button", "MimironHelpButton", UIParent)
button:SetScript("OnClick", function() MimironHelp.toggle() end)
MimironHelp.bind = function()
    if InCombatLockdown() then return end
    SetOverrideBindingClick(button, false, MimironHelpKey, "MimironHelpButton")
end
local events = CreateFrame("Frame")
events:RegisterEvent("PLAYER_LOGIN")
events:RegisterEvent("PLAYER_REGEN_ENABLED")
events:SetScript("OnEvent", function() MimironHelp.bind() end)
