-- Cancel means empty: a chat box that closes, or that gets Escape, is left empty. Blizzard's own
-- Escape handler should already clear the text, but an in-game check (Nov 2026) saw Escape close the
-- box and keep it, and in the "im" chat style the box can stay shown (faded) instead of hiding, so
-- OnHide alone would never fire. Three post-hooks (OnHide, OnEscapePressed, OnEditFocusLost) and a
-- poll (below) empty the box: no secure function is replaced, nothing is read beyond comparing with "",
-- stored or reported, and nothing is sent.
-- Trade-off: a keyboard player also loses a half-typed draft when Escape is pressed, the UI hides, or the
-- box sits shown and unfocused for 0.5 to 0.75 s (see the poll below).
-- For a controller player a stale draft that a later Enter would send is the worse hazard.
local function empty(box)
    pcall(function()
        if box:GetText() ~= "" then box:SetText("") end
    end)
end

-- Focus lost (WoW's own Back or the menu wheel took it): Blizzard's OnEditFocusLost may or may not
-- run in this client, so the box is also emptied by the poll below. The hook only speeds that up: it
-- empties one frame later, and only if the SAME box has not regained focus by then (a click or tab
-- that hands focus straight back). C_Timer.After(0) moves the write out of the hook's own call
-- chain; it does not remove taint: this closure is still add-on code, so SetText still fires the
-- box's secure OnTextChanged handler from insecure context. Without C_Timer the write is
-- synchronous, inside the hook. On a hand-over to ANOTHER box, the old one has no focus a frame
-- later and is emptied too, which is wanted.
local function emptyIfUnfocused(box)
    local function later()
        if not (box.HasFocus and box:HasFocus()) then empty(box) end
    end
    if C_Timer and C_Timer.After then C_Timer.After(0, later) else later() end
end

-- Poll, no events: a box that is shown, holds text and has had no focus for UNFOCUSED_DRAWS draws in a
-- row (0.25 s apart) is emptied. At normal frame rates that is 0.5 to 0.75 s after the focus loss (the
-- first sample falls up to 0.25 s later). The count is draws, not wall time, so a hitch stretches it.
-- State only: nothing is asked of the core, and the text is only compared with "". Any focus, an empty
-- box or a hide restarts the count.
local DRAW, UNFOCUSED_DRAWS = 0.25, 3
local boxes, idle = {}, {}
local function isStale(box)
    return box:IsShown() and not box:HasFocus() and box:GetText() ~= ""
end
local function poll(box)
    local ok, stale = pcall(isStale, box)
    if not (ok and stale) then idle[box] = nil; return end
    idle[box] = (idle[box] or 0) + 1
    if idle[box] >= UNFOCUSED_DRAWS then idle[box] = nil; empty(box) end
end
local elapsed = 0
local ticker = CreateFrame and CreateFrame("Frame")
if ticker then
    ticker:SetScript("OnUpdate", function(_, dt)
        elapsed = elapsed + dt
        if elapsed < DRAW then return end
        elapsed = 0
        for _, box in ipairs(boxes) do poll(box) end
    end)
end

local function hidden(box) idle[box] = nil; empty(box) end

for i = 1, NUM_CHAT_WINDOWS or 10 do
    local box = _G["ChatFrame" .. i .. "EditBox"]
    if box and box.HookScript then
        box:HookScript("OnHide", hidden)
        box:HookScript("OnEscapePressed", empty)
        box:HookScript("OnEditFocusLost", emptyIfUnfocused)
        boxes[#boxes + 1] = box
    end
end
