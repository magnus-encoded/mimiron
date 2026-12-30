-- Cancel means empty: a chat box that closes, or that gets Escape, is left empty. Blizzard's own
-- Escape handler should already clear the text, but an in-game check (Nov 2026) saw Escape close the
-- box and keep it, and in the "im" chat style the box can stay shown (faded) instead of hiding, so
-- OnHide alone would never fire. Both are post-hooks: no secure function is replaced, nothing is read
-- beyond comparing with "", stored or reported, and nothing is sent.
-- Trade-off: a keyboard player also loses a half-typed draft when Escape is pressed or the UI hides.
-- For a controller player a stale draft that a later Enter would send is the worse hazard.
local function empty(box)
    pcall(function()
        if box:GetText() ~= "" then box:SetText("") end
    end)
end

for i = 1, NUM_CHAT_WINDOWS or 10 do
    local box = _G["ChatFrame" .. i .. "EditBox"]
    if box and box.HookScript then
        box:HookScript("OnHide", empty)
        box:HookScript("OnEscapePressed", empty)
    end
end
