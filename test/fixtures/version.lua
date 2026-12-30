-- Run only on the test machine. /mimiron version under three metadata APIs.
local lines
DEFAULT_CHAT_FRAME = { AddMessage = function(_, text) lines[#lines + 1] = text end }
function CreateFrame()
    return { RegisterEvent = function() end, SetScript = function() end }
end
SlashCmdList = {}
local function run()
    lines = {}
    SlashCmdList = {}
    dofile("addon/Mimiron/Mimiron.lua")
    SlashCmdList.MIMIRON("version")
    assert(#lines == 1, "version prints exactly one line")
    return lines[1]
end
local function meta(addon, field)
    assert(addon == "Mimiron" and field == "Version", "asks for Mimiron's Version")
    return "abc1234"
end
-- 1. The namespaced API is present (it wins over the global).
C_AddOns = { GetAddOnMetadata = meta }
GetAddOnMetadata = function() return "global" end
assert(run() == "Mimiron: build abc1234", "C_AddOns.GetAddOnMetadata")
-- 2. Only the global exists, including a C_AddOns table without the function.
C_AddOns = {}
GetAddOnMetadata = meta
assert(run() == "Mimiron: build abc1234", "global GetAddOnMetadata")
C_AddOns = nil
assert(run() == "Mimiron: build abc1234", "no C_AddOns table")
-- 3. Neither exists, or the field is missing.
GetAddOnMetadata = nil
assert(run() == "Mimiron: build unknown", "neither API")
GetAddOnMetadata = function() return nil end
assert(run() == "Mimiron: build unknown", "missing field")
print("ok version")
