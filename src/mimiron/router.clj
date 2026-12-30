(ns mimiron.router
  "The chat router as pure functions: state in, state and actions out."
  (:require [clojure.string :as str]
            [mimiron.auction :as auction]
            [mimiron.bindings :as bindings]
            [mimiron.fill :as fill]
            [mimiron.mail :as mail]
            [mimiron.quantity :as quantity]
            [mimiron.roster :as roster]
            [mimiron.sounds :as sounds]))

(def channels
  "In D-pad order. The newer channels follow the older ones; the order is open for the owner."
  ["say" "party" "guild" "raid" "battleground" "yell" "general" "reply"
   "officer" "raid warning" "trade" "lfg" "instance"])

;; Officer, raid warning and instance are in WoW Forever's ChatTypeInfo (wow-ui-source, branch
;; forever, 1.60.1). Trade and LFG are numbered channels, assumed /2 and /4. A channel the player
;; can't use (officer without the rank, raid warning without lead or assist) still switches the
;; mode: WoW's own error answers the line.
(def ^:private slash
  {"say" "/s" "party" "/p" "guild" "/g" "raid" "/raid" "battleground" "/bg" "yell" "/y"
   "general" "/1" "reply" "/r" "officer" "/o" "raid warning" "/rw" "trade" "/2" "lfg" "/4"
   "instance" "/i"})

;; How a channel is spelt where it isn't plain lower case: on the powerline, and as a hotword
;; (Whisper writes the letters as "LFG").
(def ^:private spelt {"lfg" "LFG"})

;; Likely speech-to-text mishearings, mapped to the channel meant.
(def ^:private channel-words
  {"si" "say" "sei" "say"
   "gruppe" "party" "parti" "party" "laug" "guild"
   "say" "say" "sigh" "say" "c" "say" "see" "say" "sea" "say"
   "party" "party" "potty" "party" "parity" "party" "pardee" "party"
   "guild" "guild" "guilt" "guild" "gild" "guild"
   "yell" "yell" "yelled" "yell" "yelp" "yell" "yellow" "yell"
   "raid" "raid" "rate" "raid" "red" "raid"
   "battleground" "battleground" "battle ground" "battleground"
   "battlegrounds" "battleground" "bg" "battleground"
   "general" "general" "generals" "general" "general chat" "general"
   "jeneral" "general"
   "reply" "reply" "replies" "reply" "replay" "reply"
   "officer" "officer" "officer chat" "officer"
   "raid warning" "raid warning" "rw" "raid warning"
   "trade" "trade" "trade chat" "trade"
   "lfg" "lfg" "l f g" "lfg" "lfg chat" "lfg" "looking for group" "lfg"
   "looking for a group" "lfg"
   "instance" "instance" "instance chat" "instance"})

;; "cat with" is how the recogniser has heard "chat with".
(def ^:private chat-prefixes ["chat with " "chat to " "chat in " "cat with " "cat to " "cat in " "chat "])
(def ^:private switch-phrases #{"switch channel" "switch channels" "change channel" "which channel"})
(def ^:private stop-phrases #{"stop chat" "stop chatting" "end chat" "chat off" "chat mode off"})
(def ^:private pause-phrases #{"pause chat" "pause dictation"})
(def ^:private resume-phrases #{"resume chat" "resume dictation"})
;; Bare "reply" picks the reply channel (/r, the last whisperer), like "chat with reply".
(def ^:private reply-phrases #{"reply" "replay"})

(def voice-action-bindings
  "Phrase to the WoW binding action it presses, one key each. Panel actions are from WoW Forever's
  Bindings_Camelot.xml (wow-ui-source, branch forever); their default keys are in bindings.clj."
  {"mimiron help" "MIMIRON_HELP" "mimiron hjelp" "MIMIRON_HELP"
   "screenshot" "SCREENSHOT" "take a screenshot" "SCREENSHOT"
   "take screenshot" "SCREENSHOT"
   "open spells" "TOGGLESPELLBOOK" "open spell book" "TOGGLESPELLBOOK"
   "open spellbook" "TOGGLESPELLBOOK"
   "open bags" "OPENALLBAGS" "open bag" "OPENALLBAGS"
   "open map" "TOGGLEWORLDMAP"
   "open character" "TOGGLECHARACTER0" "open character sheet" "TOGGLECHARACTER0"
   "open character pane" "TOGGLECHARACTER0" "open character panel" "TOGGLECHARACTER0"
   "open reputation" "TOGGLECHARACTER2" "open reputations" "TOGGLECHARACTER2"
   "open currency" "TOGGLECURRENCY" "open currencies" "TOGGLECURRENCY"
   "open honor" "TOGGLECHARACTER4" "open pvp" "TOGGLECHARACTER4" "open p v p" "TOGGLECHARACTER4"
   "open talents" "TOGGLETALENTS" "open talent" "TOGGLETALENTS" "open talent tree" "TOGGLETALENTS"
   "open professions" "TOGGLEPROFESSIONBOOK" "open profession book" "TOGGLEPROFESSIONBOOK"
   "open profession" "TOGGLEPROFESSIONBOOK"
   "open quest log" "TOGGLEQUESTLOG" "open quests" "TOGGLEQUESTLOG" "open quest" "TOGGLEQUESTLOG"
   "open guild" "TOGGLEGUILDTAB"
   "open friends" "TOGGLESOCIAL" "open friends list" "TOGGLESOCIAL" "open social" "TOGGLESOCIAL"
   "open raid" "TOGGLERAIDTAB"
   "open group finder" "TOGGLEGROUPFINDER" "open looking for group" "TOGGLEGROUPFINDER"
   "open lfg" "TOGGLEGROUPFINDER" "open l f g" "TOGGLEGROUPFINDER"
   "open collections" "TOGGLECOLLECTIONS" "open mounts" "TOGGLECOLLECTIONS"})

(defn- voice-action
  "The binding action a phrase presses; \"open the map\" and \"open my bags\" count too."
  [said]
  (voice-action-bindings (str/replace said #"^open (the|my) " "open ")))

;; Whole commands a phrase drafts for A, one each. A fixed list: no emotes or
;; /invite (issue #2), nothing free-form. "mimiron" before a phrase is optional.
(def ^:private commands
  {"roll" "/roll" "roll the dice" "/roll" "roll dice" "/roll"
   "reload ui" "/reload" "reload the ui" "/reload" "reload interface" "/reload"
   "guild names on" "/mimiron guildnames on" "guildnames on" "/mimiron guildnames on"
   "guild names off" "/mimiron guildnames off" "guildnames off" "/mimiron guildnames off"
   "link on" "/mimiron link on" "game link on" "/mimiron link on"
   "link off" "/mimiron link off" "game link off" "/mimiron link off"
   "mimiron status" "/mimiron status"
   ;; Where push-to-talk goes while voice chat is on (docs/notes/voice-chat-ptt.md).
   "push to talk voice" "/mimiron ptt voice" "ptt voice" "/mimiron ptt voice"
   "push to talk dictation" "/mimiron ptt dictation" "ptt dictation" "/mimiron ptt dictation"})

(defn- command-for [said]
  (or (commands said) (commands (str/replace said #"^mimiron " ""))))

;; :situation is the add-on's latest {:group :auction} (game link); :auction is auction mode;
;; :help shows auction mode's phrases on the powerline until the next utterance.
(def initial {:channel nil :paused false :switching false :draft false
              :situation nil :auction false :help false})

(defn- drafted
  "A whole command this utterance drafts for A, or nil: a fixed command phrase anywhere, or
  in auction mode a field phrase's `/mimiron ah` line (fair-play exception 3)."
  [said parsed]
  (or (command-for said) (auction/command parsed)))

;; The channel each group makes the default.
(def ^:private situation-channels
  {:solo "say" :party "party" :raid "raid" :battleground "battleground"})

(def ^:private enter {:type "key" :key "enter"})
(def ^:private escape {:type "key" :key "escape"})
;; B: select all, delete, Escape. An in-game check (Nov 2026) saw Escape alone close the box and keep
;; the text; the Mimiron add-on (ChatCancel.lua) now also empties the box on Escape and on hide, so
;; this sequence is belt and braces. Alternative rejected: one Backspace per typed character. WoW turns
;; "/g " into a header, so the box holds fewer characters than Mimiron typed and the count would be wrong.
;; The :draft-focus mark ("the box was seen focused") belongs to one draft: it starts unset with
;; every draft that begins, and goes with the draft on A, B and the focus drop. Stop phrases
;; rebuild the state from `initial`, which clears it too.
(defn- start-draft [state]
  (cond-> (assoc state :draft true) (not (:draft state)) (dissoc :draft-focus :draft-unseen)))

(defn- end-draft [state] (-> state (assoc :draft false) (dissoc :draft-focus :draft-unseen)))

(def ^:private cancel-draft
  [{:type "key" :key "a" :mods ["ctrl"]} {:type "key" :key "backspace"} escape])

(defn normalize [text]
  (->> (str/split (str/replace (str/lower-case (str/replace text #"^[\s\p{P}]+|[\s\p{P}]+$" "")) #"[^a-z0-9' ]" " ") #"\s+")
       (remove str/blank?)
       (str/join " ")))

(defn- channel-for
  "A channel word, tolerating a spoken plural or possessive (\"guilds\", \"guild's\")."
  [word]
  (or (channel-words word)
      (channel-words (str/replace word #"'?s$" ""))
      ({"parties" "party"} word)))

;; How the recogniser hears "chat" and "with" (docs/notes/mode-switch-speech.md). A heard
;; "that" or "check your" is not a trigger: a lead needs a connector and a channel after it.
(def ^:private chat-leads
  #{"sjatt" "chatt" "chat" "chet" "chad" "chap" "chapp" "chart" "cat" "shat" "shut" "short" "check" "jaap"})
(def ^:private connectors #{"med" "with" "wit" "was" "would" "will" "to" "in" "be" "we"})
;; Never a channel, however close it sounds ("chat with you" is a chat line).
(def ^:private not-channels
  #{"you" "ya" "yeah" "yes" "yo" "us" "me" "him" "her" "them" "someone" "somebody" "sis"
    "trader" "deg" "dem" "meg" "oss" "ham" "henne" "han" "hun" "noen" "alle"
    "dere" "den" "det" "venner"})

;; Spoken words the alias map could not foresee are matched by sound (mimiron.sounds),
;; but only in the slot after a trigger, never a bare word, and only against channels of as
;; many words as were heard: two heard words ("out there") never make a short one ("trade").
(def ^:private by-sound
  (reduce (fn [m c] (assoc-in m [(count (str/split c #" ")) c] c)) {} channels))

(defn- closest-channel [slot]
  (sounds/closest (by-sound (count slot) {}) (str/join " " slot)))

(def mode-hotwords
  "English mode words, leaving half the hint budget for names."
  (into (mapv #(spelt % %) channels)
        ["switch channel" "chat in english" "chat in norwegian"]))

(def norwegian-mode-hotwords
  "Whole English channel commands while dictating Norwegian; at most sixteen hints."
  (into (mapv #(str "chat with " (spelt % %)) channels)
        ["switch channel" "chat in english" "chat in norwegian"]))

(defn- sounds-like-a-switch
  "\"<chat-like> <connector> [the|a] <one or two words>\": the channel meant, by alias or sound."
  [said]
  (let [[lead connector & more] (str/split said #" ")
        slot (cond->> more (#{"the" "a"} (first more)) rest)]
    (when (and (chat-leads lead) (connectors connector) (<= 1 (count slot) 2))
      (let [heard (str/join " " slot)]
        (when-not (not-channels heard)
          (or (channel-for heard) (closest-channel slot)))))))

(defn- chosen-channel [said]
  (or (some #(when (str/starts-with? said %)
               ;; "chat with the say": drop a heard article before the channel.
               (channel-for (str/replace (subs said (count %)) #"^(the|a) " "")))
            chat-prefixes)
      (sounds-like-a-switch said)))

;; Exact whole-phrase aliases keep ordinary dictation out of the command path.
(def ^:private language-phrases
  ;; normalize folds å to a space, so på is matched as "p" here.
  (into {}
        (for [lead ["chat" "chatt" "sjatt" "cat" "chet"]
              connector ["in" "i" "p" "pa"]
              [language words] [["no" ["norwegian" "norweigan" "norway" "norsk" "norskt" "bokm l"]]
                                ["en" ["english" "inglish" "engelsk" "englesk"]]]
              word words]
          [(str lead " " connector " " word) language])))

(defn- whisper-target
  "For a \"whisper <name>\" utterance, the known name meant (nil when unknown), else ::none."
  [said names]
  (if-let [[_ heard] (re-matches #"whisper(?: to)?(?: (.*))?" said)]
    (roster/match-name names heard)
    ::none))

(defn- command [{:keys [channel target]}]
  (if (= "whisper" channel) (str "/w " target) (slash channel)))

(defn- speech-key [key]
  ;; No binding may turn speech into a send, even when chat was opened manually.
  (when-not (#{"enter" "escape"} (:key key)) key))

(defn speech*
  "Handles one utterance. Returns [state actions {:outcome ... :category ...}].
  `shape` restyles a yelled line (same words) before it is typed; by default
  the line is typed as heard. `names` (party and guild) are who \"whisper <name>\"
  may pick."
  ([state bound text] (speech* state bound text identity))
  ([state bound text shape] (speech* state bound text shape []))
  ([state bound text shape names] (speech* state bound text shape names false))
  ([state bound text shape names command-only?]
   (if-not (string? text)
     [state [] {:outcome "unmatched" :category "other"}]
     (let [;; Help shows until the next utterance, whatever it is.
           {:keys [channel paused] :as state} (-> state (assoc :help false) (dissoc :notice))
           ;; Match punctuation around the prefix without rewriting field contents.
           ;; A channel command after "type" wins over filling a field. Restrict
           ;; the recogniser's extra "type" repair to that channel slot only.
           ;; Prefix punctuation ends at whitespace; punctuation after it is payload.
           raw-fill (re-matches #"(?is)^[\s\p{P}]*type(?:\p{P}*\s+(.*))?$" text)
           fill-command (some-> (second raw-fill) normalize
                                (str/replace #"^(chat (?:with|to|in) )type " "$1"))
           channel-command? (and raw-fill (seq fill-command) (or (chosen-channel fill-command)
                                                                 (reply-phrases fill-command)
                                                                 (not= ::none (whisper-target fill-command names))))
           fill (when-not channel-command? raw-fill)
           words (some-> (second fill) str/trim fill/prepare)
           said (if channel-command? fill-command (normalize text))
           mail-fill (when (true? (get-in state [:windows :mail])) (mail/draft text))
           quantity-window (cond (str/starts-with? said "trade") :trade
                                 (str/starts-with? said "vendor") :merchant
                                 :else :stack-split)
           quantity-fill (when (true? (get-in state [:windows quantity-window]))
                           (quantity/draft text))
           fill-line (or (:line quantity-fill) (:line mail-fill)
                         (when (and fill (seq words)) (str "/mimiron fill " words)))
           quantity-open (bindings/key-for bound "OPENCHATSLASH")
           ;; Auction phrases count only in auction mode; elsewhere the same words are chat.
           phrase (when (:auction state) (auction/parse said))
           target (whisper-target said names)
           line (fn [] (let [t (str/trim text)] (if (= "yell" channel) (shape t) t)))]
       (cond
         ;; WoW's command chat has a 255-byte budget, including the slash prefix.
         (and fill-line (> (alength (.getBytes ^String fill-line "UTF-8")) 255))
         [(assoc state :notice "too long") [] {:outcome "refused" :category "fill"}]
         (and quantity-fill (:line quantity-fill) (not (:draft state))
              quantity-open (not (#{"enter" "escape"} (:key quantity-open))))
         [(start-draft state)
          [quantity-open {:type "text" :text (subs (:line quantity-fill) 1)}]
          {:outcome "matched" :category "fill"}]
         (and (:line mail-fill) (not (:draft state))
              (true? (get-in state [:windows :mail])))
         [(start-draft state) [enter {:type "text" :text (:line mail-fill)}]
          {:outcome "matched" :category "fill"}]
         (and fill (not (:draft state)) (seq words)
              (not (re-find #"[\r\n]" text)))
         [(start-draft state)
          [enter {:type "text" :text (str "/mimiron fill " words)}]
          {:outcome "matched" :category "fill"}]
         ;; A recognized fill is consumed even when invalid, unsafe, or a draft is
         ;; already open. Never append its amount or command text to a chat draft.
         (or fill mail-fill quantity-fill)
         [(assoc state :notice (cond fill "text fill refused"
                                     mail-fill "mail fill refused"
                                     :else "quantity fill refused"))
          []
          {:outcome "refused" :category "fill"}]
         (language-phrases said)
         (if channel
           [(-> state
                (assoc-in [:language-overrides channel] (language-phrases said))
                (assoc :notice (str (spelt channel (str/capitalize channel)) ": "
                                    (if (= "no" (language-phrases said)) "Norwegian" "English"))))
            []
            {:outcome "matched" :category "channel"}]
           [(assoc state :notice "Pick a channel first")
            []
            {:outcome "refused" :category "channel"}])
         (and channel (switch-phrases said))
         [(assoc state :switching true :auction false) [] {:outcome "matched" :category "channel"}]
         ;; Mode changes cannot safely close a box: it may now belong to the player.
         ;; The situation and auction mode belong to the game, not to the chat mode.
         (stop-phrases said)
         [(merge initial (select-keys state [:draft :situation :auction :language-overrides :focus-reports :frame-rev]))
          []
          {:outcome "matched" :category "channel"}]
         (and channel (pause-phrases said))
         [(assoc state :paused true) [] {:outcome "matched" :category "channel"}]
         (and channel (resume-phrases said))
         [(assoc state :paused false) [] {:outcome "matched" :category "channel"}]
         ;; Any "whisper ..." is a mode change; an unknown name changes nothing.
         ;; Picking a channel also leaves auction mode: the player's pick wins until the next change.
         (nil? target) [state [] {:outcome "unmatched" :category "channel"}]
         (not= ::none target)
         [(assoc state :channel "whisper" :target target
                 :paused false :switching false :auction false)
          []
          {:outcome "matched" :category "channel"}]
         (reply-phrases said)
         [(assoc state :channel "reply" :paused false :switching false
                 :auction false)
          []
          {:outcome "matched" :category "channel"}]
         (chosen-channel said)
         [(assoc state :channel (chosen-channel said)
                 :paused false :switching false :auction false)
          []
          {:outcome "matched" :category "channel"}]
         ;; Mimiron's own state only: the house stays open, and only its next opening re-enters.
         (= :leave (:id phrase))
         [(assoc state :auction false) [] {:outcome "matched" :category "panel"}]
         (= :help (:id phrase))
         [(assoc state :help true) [] {:outcome "matched" :category "panel"}]
         ;; Screenshot can fire with a draft: PrintScreen types no character.
         ;; Other voice actions would type letters into the open chat box.
         (voice-action said)
         (let [action-name (voice-action said)
               category (if (= "SCREENSHOT" action-name) "action" "panel")
               k (and (or (not (:draft state)) (= "SCREENSHOT" action-name))
                      (speech-key (bindings/key-for bound action-name)))]
           (cond
             k [state [k] {:outcome "matched" :category category}]
             ;; An open draft blocks panels on purpose; only a missing key is worth telling.
             (:draft state) [state [] {:outcome "refused" :category category}]
             :else [(assoc state :notice (str "No key bound: " (str/replace said #"^open (the |my )?" "")))
                    []
                    {:outcome "refused" :category category}]))
         ;; A command opens its own box and waits for A; it never joins an open draft.
         (drafted said phrase)
         (let [category (if (command-for said) "action" "fill")]
           (if (:draft state)
             [state [] {:outcome "refused" :category category}]
             [(start-draft state)
              [enter {:type "text" :text (drafted said phrase)}]
              {:outcome "matched" :category category}]))
         ;; Enter opens the box on every keyboard layout; "/" is layout-dependent.
         ;; With a draft the box is already open, so extending it sends no key:
         ;; Enter would send the draft. Auction mode types nothing into chat.
         ;; Command normalization drops non-ASCII letters; dictation eligibility
         ;; must use the original text so those utterances reach validation too.
         (and (not command-only?) channel (not paused) (not (:auction state))
              (not (str/blank? text)))
         ;; Reject unexpected scripts before opening or extending chat. Keep only
         ;; a fixed notice, never the rejected transcript, in state or logs.
         (if (re-matches #"[\p{IsLatin}\p{P}\p{Zs}\x20-\x7E\t]*" text)
           [(start-draft state)
            (if (:draft state)
              [{:type "text" :text (str " " (line))}]
              [enter {:type "text" :text (str (command state) " " (line))}])
            {:outcome "matched" :category "channel"}]
           [(assoc state :notice "didn't catch that, say it again")
            []
            {:outcome "refused" :category "channel"}])
         :else [state [] {:outcome "unmatched" :category "other"}])))))

(defn speech
  "Handles one utterance. Returns [state actions]. `shape` restyles a yelled
  line (same words) before it is typed; by default the line is typed as heard.
  `names` (party and guild) are who \"whisper <name>\" may pick."
  ([state bound text] (speech state bound text identity))
  ([state bound text shape] (speech state bound text shape []))
  ([state bound text shape names] (speech state bound text shape names false))
  ([state bound text shape names command-only?]
   (let [[s actions _] (speech* state bound text shape names command-only?)]
     [s actions])))

(defn- step [channel delta]
  (let [i (.indexOf ^java.util.List channels channel)]
    (channels (mod (+ i delta) (count channels)))))

(def pad-bindings
  {"switching" (array-map "dpad_up" "Previous channel" "dpad_down" "Next channel"
                          "east" "Finish choosing channel" "start" "Finish choosing channel")
   "draft" (array-map "south" "Send draft" "east" "Cancel draft")})

(defn help-rows
  "Static vocabulary only; no player names, field values or message content."
  []
  (concat
   (for [[phrase action] voice-action-bindings]
     ;; The effect is the binding action's name; mimiron.help words it for the panel.
     ["voice" phrase action])
   (for [channel channels] ["channels" (str "chat with " channel) (str "Choose " channel " chat")])
   [["channels" "whisper <name>" "Choose a known player for whispering"]]
   (for [[phrases effect] [[switch-phrases "Choose channel with D-pad"]
                           [stop-phrases "Stop chat"] [pause-phrases "Pause dictation"]
                           [resume-phrases "Resume dictation"]]
         phrase phrases] ["modes" phrase effect])
   (for [phrase (distinct (concat mode-hotwords norwegian-mode-hotwords))]
     ["modes" phrase
      (cond
        (= phrase "switch channel") "Choose channel with D-pad"
        (= phrase "chat in english") "Dictate English in this channel"
        (= phrase "chat in norwegian") "Dictate Norwegian in this channel"
        :else (str "Choose chat channel: " (str/replace phrase "chat with " ""))) ])
   (for [[phrase line] commands] ["voice" phrase (str "Draft " line "; A confirms")])
   (for [[mode buttons] pad-bindings [button effect] buttons] [mode button effect])
   [["voice" "type <words>" "Draft a focused field fill; A confirms"]]
   (for [field mail/fields]
     ["mail" (str "mail " field " <value>") "Draft one mail field fill; A confirms; never sends mail"])
   (for [[phrase target] quantity/targets]
     [(case target "gold" "trade" "vendor" "merchant" "stack-split")
      (str phrase " <number>") "Draft one quantity fill; A confirms"])
   (for [p auction/phrases trigger (:triggers p)]
     ["auction" (str trigger (when (not= :none (:slot p)) (str " <" (name (:slot p)) ">"))) (:does p)])))

(declare button*)

(defn button
  "Handles one button press or release; clears any no-key notice. See `button*`."
  [state via name pressed?]
  (if (and (#{:pad :request} via) (string? name) (boolean? pressed?))
    (button* (dissoc state :notice) via name pressed?)
    [state []]))

(defn- button*
  "Handles one button press or release. `via` is :pad for a virtual-pad override,
  where the plugin presses Enter itself, or :request for a button request.
  The core sends Enter on request-side South; release clears its draft. Returns [state actions]."
  [{:keys [channel switching draft] :as state} via name pressed?]
  (cond
    (and switching pressed? (#{"dpad_up" "dpad_down"} name))
    [(update state :channel step (if (= name "dpad_up") -1 1)) []]

    (and switching pressed? (#{"east" "start"} name)) [(assoc state :switching false) []]
    (and draft pressed? (= name "east")) [(end-draft state) cancel-draft]
    (and draft pressed? (= name "south") (= via :pad)) [(end-draft (assoc state :switching false)) [enter]]
    (and draft (not pressed?) (= name "south") (= via :request)) [(end-draft (assoc state :switching false)) []]
    :else [state []]))

(defn focus
  "Leaving the game ends switching. A draft stays: WoW keeps its chat box open,
  so the next utterance must extend it, not press Enter on it."
  [state in-game?]
  (if in-game? state (assoc state :switching false)))

(def ^:private unseen-draws
  "New add-on revisions (one per 0.25 s tick), unfocused, after which a draft that was never seen focused is dropped.
  The poll in ChatCancel.lua empties an unfocused shown box after 3 draws (plus up to one
  draw of sampling lag); 4 here closes the window in which the box is empty but the core
  still holds a draft to about one draw. Draws and focus are both handled on the client's
  main thread, so a hitch delays Enter's focus and the draws together: Enter-to-focus is a
  frame or two, far below 4 revisions (at least about 0.75 s of client time, whatever events draw in between)."
  4)

(defn chat-focus
  "Drops a draft whose chat box lost keyboard focus (the game link's :chat-focus flag), for
  example when WoW's own menu or Back took it. Only after the box was seen focused with this
  draft, so the lag between typing Enter and the box taking focus never cancels one. Without
  focus, extending the draft would type its words into the game. A draft never seen focused
  (Enter swallowed by another box) is dropped after `unseen-draws` unfocused add-on draws,
  counted by the strip's :revision (the add-on bumps it once per 0.25 s tick): a frame repeating the
  previous revision is the same draw sampled again and neither counts nor drops, and a frame
  with no revision is not fresh. Client hitches do not matter. The drop needs 4 probe samples
  with new revisions: contract section 3 has the core sampling at about 4 Hz (at least 1 Hz), so
  about 1 s. A slower probe makes the drop later (the safe side, a longer empty-box window),
  never earlier. It applies only once this link session has shown
  focus true at least once (:focus-reports): an older add-on without the flag never sets it,
  and must not lose every draft. main.clj clears :focus-reports on a new add-on session.
  Limits: a /reload that draws the same session byte (1 in 255) is not a new session, so
  :focus-reports survives a swap to an add-on without the bit; and a first session whose very
  first draft is swallowed never drops it, because focus was never seen. State only, never an
  action.
  Runs only on a decoded frame: while the game is not in focus, the link is down or the strip
  is missing (a loading screen), nothing is counted, dropped or cleared."
  [state {:keys [chat-focus revision]}]
  (let [fresh? (and revision (not= revision (:frame-rev state)))
        state (cond-> state
                revision (assoc :frame-rev revision)
                chat-focus (assoc :focus-reports true))
        unseen (cond-> (:draft-unseen state 0) fresh? inc)]
    (cond (not (:draft state)) (dissoc state :draft-focus :draft-unseen)
          chat-focus (-> state (assoc :draft-focus true) (dissoc :draft-unseen))
          (:draft-focus state) (end-draft state)
          (not (:focus-reports state)) state
          (>= unseen unseen-draws) (end-draft state)
          :else (assoc state :draft-unseen unseen))))

(defn situation
  "Follows the game link's {:group :auction}. Joining a group makes its channel the default only
  while no channel is chosen (chat off); a chosen channel never moves with the group. The auction house opening enters auction mode; closing it leaves it, back to the
  channel underneath. Only changes count: the first situation seen is recorded. Mimiron's own
  state only, never an action."
  [state {:keys [group auction]}]
  (let [before (:situation state)
        regrouped? (and before group (not= group (:group before)))
        opened? (and auction (not (:auction before)))
        closed? (and before (not auction) (:auction before))]
    (cond-> (assoc state :situation {:group group :auction (boolean auction)})
      ;; Owner ruling (#12 Q1): a chosen channel only moves by a manual switch.
      (and regrouped? (nil? (:channel state)) (not= :solo group))
      (assoc :channel (situation-channels group))
      opened? (assoc :auction true :help false)
      closed? (assoc :auction false :help false))))

(defn status
  "The powerline text: auction mode (its phrases after \"auction help\"), else the channel,
  marked while paused or switching."
  [{:keys [channel target paused switching auction help notice]}]
  (cond
    (and auction help) auction/help-text
    notice notice
    auction "Auction"
    channel
    (str (spelt channel (str/capitalize channel))
         ;; The realm would crowd the powerline; the draft keeps it.
         (when (= "whisper" channel) (str " " (first (str/split target #"-" 2))))
         (cond switching " ↕" paused " (paused)"))))

(defn overrides
  "The pad buttons to keep from the game in this state."
  [{:keys [switching draft]}]
  (vec (distinct (concat (when switching (keys (pad-bindings "switching")))
                         (when draft (keys (pad-bindings "draft")))))))
