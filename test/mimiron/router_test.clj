(ns mimiron.router-test
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [mimiron.router :as r]
            [mimiron.bindings :as b]))

(defn- say [state & texts]
  (reduce (fn [s t] (first (r/speech s {} t))) state texts))

(defn- press [state via name]
  (first (r/button state via name true)))

(deftest mishearings-pick-the-intended-channel
  (doseq [[said channel] [["Chat with party." "party"] ["chat with potty" "party"]
                          ["chat with guilt" "guild"] ["Chat with rate" "raid"]
                          ["chat with battle ground" "battleground"] ["chat with sigh" "say"]]]
    (is (= channel (:channel (say r/initial said))) said)))

(deftest plurals-and-possessives-pick-the-intended-channel
  (doseq [[said channel] [["chat with guilds" "guild"] ["Chat with says." "say"]
                          ["chat with raids" "raid"] ["chat with parties" "party"]
                          ["chat with guild's" "guild"] ["chat with party's" "party"]]]
    (is (= channel (:channel (say r/initial said))) said)))

(deftest heard-variants-of-the-trigger-and-channel
  (doseq [[said channel] [["cat with yells" "yell"] ["cat with yell" "yell"]
                          ["cat in party" "party"] ["chat with yelp" "yell"] ["chat-with-yellow" "yell"]
                          ["Chat with yell." "yell"] ["chat with the say" "say"]
                          ["chat with a party" "party"]]]
    (is (= channel (:channel (say r/initial said))) said)))

(deftest plural-does-not-leave-chat-mode-on-while-in-a-channel
  (let [s (say r/initial "chat with say")]
    (is (= "guild" (:channel (say s "chat with guilds"))))
    (is (empty? (second (r/speech s {} "chat with guilds"))))))

(deftest unknown-channel-keeps-mode-off
  (is (nil? (:channel (say r/initial "chat with banana")))))

(deftest dictation-without-mode-is-left-alone
  (is (= [] (second (r/speech r/initial {} "hello there")))))

(deftest channel-is-sticky-and-opens-chat-first
  (let [s (say r/initial "chat with guild")]
    (is (= [{:type "key" :key "enter"} {:type "text" :text "/g one"}]
           (second (r/speech s {} "one"))))
    (is (= [{:type "key" :key "enter"} {:type "text" :text "/g two"}]
           (second (r/speech (-> s (say "one") (press :pad "south")) {} "two"))))))

(deftest chat-dictation-refuses-unexpected-scripts
  (doseq [state [(say r/initial "chat with party")
                 (say r/initial "chat with party" "hello")]
          text ["안녕하세요" "你好" "hello 世界" "hello Ж" "hello 😀" "😀"]]
    (let [result (atom nil)
          err (java.io.StringWriter.)
          out (with-out-str
                (binding [*err* err]
                  (reset! result (r/speech state {} text))))
          [after actions] @result]
      (is (= [] actions))
      (is (= (assoc state :notice "didn't catch that, say it again") after))
      (is (= "didn't catch that, say it again" (r/status after)))
      (is (= "" out (str err))))))

(deftest chat-dictation-allows-latin-and-common-punctuation
  (doseq [text ["æøå" "æøåÆØÅ, nå går vi!" "café" "À bientôt, señor!"
                "Let's go — 2 + 2 = 4... (ok?)"]
          state [(say r/initial "chat with party")
                 (say r/initial "chat with party" "hello")]]
    (let [[after actions] (r/speech state {} text)]
      (is (:draft after))
      (is (nil? (:notice after)))
      (is (= (if (:draft state)
               [{:type "text" :text (str " " text)}]
               [{:type "key" :key "enter"}
                {:type "text" :text (str "/p " text)}])
             actions)))))

(deftest speech-never-posts-without-a
  (testing "a second utterance extends the draft instead of pressing Enter"
    (let [s (say r/initial "chat with party" "background talk")]
      (is (= [{:type "text" :text " more talk"}] (second (r/speech s {} "more talk"))))))
  (testing "only A presses Enter on an open draft"
    (let [enter {:type "key" :key "enter"}
          s (say r/initial "chat with party" "one")]
      (is (not-any? #{enter} (mapcat #(second (r/speech (say s "two") {} %)) ["three" "open bags"])))
      (is (= [enter] (second (r/button s :pad "south" true)))))))

(deftest stop-chat-ends-mode
  (is (= [] (second (r/speech (say r/initial "chat with say" "stop chat") {} "hello")))))

(deftest status-follows-state
  (let [s (say r/initial "chat with party")]
    (is (nil? (r/status r/initial)))
    (is (= "Party" (r/status s)))
    (is (= "Party (paused)" (r/status (say s "pause chat"))))
    (is (= "Party ↕" (r/status (say s "switch channel"))))
    (is (every? #(<= (count %) 32)
                (for [c r/channels p [true false] w [true false]]
                  (r/status {:channel c :paused p :switching w}))))))

(deftest dpad-steps-channels-and-wraps
  (let [s (say r/initial "chat with party" "switch channel")]
    (is (= "guild" (:channel (press s :pad "dpad_down"))))
    (is (= "say" (:channel (press s :pad "dpad_up"))))
    (is (= "instance" (:channel (press (say r/initial "chat with say" "switch channel") :pad "dpad_up"))))
    (is (= "lfg" (:channel (-> s (press :pad "dpad_up") (press :pad "dpad_up") (press :pad "dpad_up")))))))

(deftest dpad-reaches-the-new-channels-after-the-old-ones
  (is (= ["say" "party" "guild" "raid" "battleground" "yell" "general" "reply"
          "officer" "raid warning" "trade" "lfg" "instance"]
         r/channels))
  (let [s (say r/initial "chat with reply" "switch channel")]
    (is (= ["officer" "raid warning" "trade" "lfg" "instance" "say"]
           (map :channel (rest (reductions (fn [s _] (press s :pad "dpad_down")) s (range 6))))))))

;; Channels WoW Forever lists in ChatTypeInfo (wow-ui-source, branch forever, 1.60.1):
;; OFFICER, RAID_WARNING, INSTANCE_CHAT; trade and LFG are numbered channels.
(deftest new-channels-open-chat-with-their-command
  (doseq [[said channel cmd] [["chat with officer" "officer" "/o"] ["chat with officers" "officer" "/o"]
                              ["chat with officer chat" "officer" "/o"]
                              ["chat with raid warning" "raid warning" "/rw"]
                              ["Chat with raid-warning." "raid warning" "/rw"]
                              ["chat with the raid warning" "raid warning" "/rw"]
                              ["chat with trade" "trade" "/2"] ["chat with trade chat" "trade" "/2"]
                              ["chat with LFG" "lfg" "/4"] ["chat with L.F.G." "lfg" "/4"]
                              ["chat with looking for group" "lfg" "/4"]
                              ["chat with looking for a group" "lfg" "/4"]
                              ["chat with instance" "instance" "/i"]
                              ["chat with instance chat" "instance" "/i"]]]
    (let [s (say r/initial said)]
      (is (= channel (:channel s)) said)
      (is (= [{:type "key" :key "enter"} {:type "text" :text (str cmd " hi")}]
             (second (r/speech s {} "hi")))
          said))))

(deftest a-channel-the-player-cannot-use-still-switches
  ;; Officer without the rank, raid warning without lead or assist: WoW answers with its
  ;; own error. Mimiron cannot know the rank and never reads the game to find out.
  (doseq [said ["chat with officer" "chat with raid warning"]]
    (let [s (say (assoc r/initial :channel "say") said)]
      (is (not= "say" (:channel s)) said)
      (is (= [] (second (r/speech (assoc r/initial :channel "say") {} said))) said))))

(deftest raid-and-raid-warning-stay-apart
  (is (= "raid" (:channel (say r/initial "chat with raid"))))
  (is (= "raid" (:channel (say r/initial "chat with raids"))))
  (is (= "raid warning" (:channel (say r/initial "chat with raid warnings")))))

(deftest new-channels-show-on-the-powerline
  (is (= ["Officer" "Raid warning" "Trade" "LFG" "Instance"]
         (map #(r/status {:channel %}) ["officer" "raid warning" "trade" "lfg" "instance"])))
  (is (= "LFG ↕" (r/status {:channel "lfg" :switching true}))))

(deftest general-opens-chat-with-the-numbered-channel
  (doseq [said ["chat with general" "chat-with-general" "chat with general chat"]]
    (let [s (say r/initial said)]
      (is (= "general" (:channel s)) said)
      (is (= [{:type "key" :key "enter"} {:type "text" :text "/1 hi"}]
             (second (r/speech s {} "hi")))))))

(deftest yell-opens-chat-with-the-yell-command
  (let [s (say r/initial "chat with yell")]
    (is (= "yell" (:channel s)))
    (is (= [{:type "key" :key "enter"} {:type "text" :text "/y look out"}]
           (second (r/speech s {} "look out"))))))

(deftest overrides-follow-state
  (let [chat (say r/initial "chat with party")]
    (is (= [] (r/overrides r/initial)))
    (is (= [] (r/overrides chat)) "Select stays free for the push-to-talk chord")
    (testing "the D-pad is held back only while switching"
      (is (= #{"dpad_up" "dpad_down" "east" "start"}
             (set (r/overrides (say chat "switch channel")))))
      (is (= [] (r/overrides (-> chat (say "switch channel") (press :pad "east"))))))
    (testing "A and B are held back only while a line is drafted"
      (is (= #{"south" "east"} (set (r/overrides (say chat "hi"))))))))

(deftest dpad-does-nothing-outside-switching
  (let [s (say r/initial "chat with party")]
    (is (= s (press s :pad "dpad_down")))))

(deftest switch-without-chat-mode-is-ignored
  (is (false? (:switching (say r/initial "switch channel")))))

(deftest b-cancels-a-draft-with-escape
  (let [s (say r/initial "chat with party" "hi")]
    (testing "Escape only closes the box, so B empties it first"
      (is (= [{:type "key" :key "a" :mods ["ctrl"]} {:type "key" :key "backspace"}
              {:type "key" :key "escape"}]
             (second (r/button s :pad "east" true)))))
    (is (= [] (second (r/button (say r/initial "chat with party") :pad "east" true))))))

(deftest a-sends-the-draft
  (let [s (say r/initial "chat with party" "hi")]
    (testing "a pad override presses Enter itself"
      (is (= [{:type "key" :key "enter"}] (second (r/button s :pad "south" true)))))
    (testing "a request-side release clears the draft sent by the core"
      (is (= [] (second (r/button s :request "south" true))))
      (is (false? (:draft (first (r/button s :request "south" false))))))))

(deftest pause-stops-dictation-and-resumes
  (let [s (say r/initial "chat with party" "pause chat")]
    (is (= [] (second (r/speech s {} "hi"))))
    (is (seq (second (r/speech (say s "resume chat") {} "hi"))))))

(deftest leaving-the-game-drops-switching-and-keeps-the-draft
  (let [s (r/focus (say r/initial "chat with party" "hi" "switch channel") false)]
    (is (false? (:switching s)))
    (is (true? (:draft s)))
    (is (= "party" (:channel s)))
    (is (= [{:type "text" :text " again"}] (second (r/speech s {} "again"))))))

(deftest mode-changes-leave-the-open-box-alone
  (let [s (say r/initial "chat with party" "hi")]
    (doseq [text ["stop chat" "chat with guild" "pause chat" "resume chat"
                  "switch channel"]]
      (let [[next actions] (r/speech s {} text)]
        (is (= [] actions))
        (is (:draft next))))
    ;; A channel change takes effect after the player sends or cancels this line.
    (is (= [{:type "text" :text " yo"}]
           (second (r/speech (say s "chat with guild") {} "yo"))))
    (is (= [] (second (r/speech s {} "open bags"))))))

(deftest voice-actions-use-bindings
  (is (= [{:type "key" :key "b"}] (second (r/speech r/initial {} "open bags"))))
  (is (= [{:type "key" :key "m"}] (second (r/speech r/initial {} "Open the map."))))
  (is (= [{:type "key" :key "j" :mods ["ctrl"]}]
         (second (r/speech r/initial {"B" "NONE" "CTRL-J" "OPENALLBAGS"} "open bags")))))

(def ^:private safety-events
  (concat
   (for [text ["hello" "more words" "" "!!!" "switch channel" "switch channels"
               "change channel" "which channel" "stop chat" "stop chatting" "end chat"
               "chat off" "chat mode off" "pause chat" "pause dictation"
               "resume chat" "resume dictation" "open spells" "open spell book"
               "open spellbook" "open bags" "open bag" "open map" "open the map"
               "chat with banana" "send" "enter" "reply" "whisper arthas" "whisper nobody" "roll" "guild names on" "mimiron probe" "mimiron focus close"]]
     [:speech text])
   (for [channel r/channels prefix ["chat with " "chat to " "chat in " "chat "]]
     [:speech (str prefix channel)])
   (for [via [:pad :request]
         button ["south" "east" "start" "select" "north" "west"
                 "dpad_up" "dpad_down" "dpad_left" "dpad_right" "unknown"]
         pressed? [true false]]
     [:button via button pressed?])
   [[:focus true] [:focus false]]))

(defn- safety-step [state [kind & args]]
  (case kind
    :speech (r/speech state {} (first args) identity ["Arthas"])
    :button (apply r/button state args)
    :focus [(r/focus state (first args)) []]))

(def ^:private enter-key {:type "key" :key "enter"})

(deftest every-reachable-router-state-requires-a-to-send
  ;; Explore to a fixed point, rather than limiting the length of sequences.
  ;; Covers every reachable combination of channel, paused, switching and draft.
  (loop [seen #{} pending #{r/initial}]
    (when (seq pending)
      (let [transitions (for [state pending event safety-events]
                          [state event (safety-step state event)])]
        (doseq [[state event [_ actions]] transitions]
          ;; Speech may press Enter only to open the box: first action, no draft.
          (is (or (= [:button :pad "south" true] event)
                  (not-any? #{ {:type "key" :key "enter"}} (if (and (= :speech (first event))
                                                                   (not (:draft state))
                                                                   (= enter-key (first actions)))
                                                            (rest actions) actions)))
                (str "unexpected send from " state " via " event)))
        (let [visited (into seen pending)
              next-states (set (map #(first (nth % 2)) transitions))]
          (recur visited (reduce disj next-states visited)))))))

(deftest manual-chat-is-untouched-while-chat-mode-is-off
  ;; The router has no observation of the manually opened box. In its initial
  ;; state, ordinary dictation and non-A buttons must leave that box alone.
  (doseq [event (concat [[:speech "hello"] [:speech "more words"]]
                       (for [via [:pad :request] button ["east" "start"] p [true false]]
                         [:button via button p])
                       [[:focus false] [:focus true]])]
    (is (= [] (second (safety-step r/initial event))) (str event))))

(deftest opening-chat-uses-enter-not-the-slash-binding
  ;; Enter opens the box on every layout; the slash key does not.
  (let [s (say r/initial "chat with party")]
    (doseq [bound [{} {"CTRL-J" "OPENCHATSLASH"} {"/" "NONE"}]]
      (is (= [{:type "key" :key "enter"} {:type "text" :text "/p hello"}]
             (second (r/speech s bound "hello")))))
    (doseq [action ["OPENALLBAGS" "TOGGLEWORLDMAP" "TOGGLESPELLBOOK"]
            key ["ENTER" "SHIFT-ENTER"]
            text ["open bags" "open map" "open spells"]]
      (is (not-any? #(= "enter" (:key %))
                    (second (r/speech r/initial {key action} text)))))))

(deftest speech-never-escapes-even-through-rebound-keys
  (doseq [channel [nil "party"]
          draft [false true]
          switching [false true]
          paused [false true]
          text ["open bags" "open map" "open spells" "hello" "stop chat"
                "chat with guild"]
          key ["ESCAPE" "SHIFT-ESCAPE"]
          action ["OPENALLBAGS" "TOGGLEWORLDMAP" "TOGGLESPELLBOOK" "OPENCHATSLASH"]]
    (let [state {:channel channel :draft draft :switching switching :paused paused}]
      (is (not-any? #(= "escape" (:key %))
                    (second (r/speech state {key action} text)))))))

(deftest dictation-after-core-sends-reopens-chat
  (let [draft (say r/initial "chat with party" "one" "switch channel")
        [sent actions] (r/button draft :request "south" false)]
    (is (= [] actions))
    (is (false? (:draft sent)))
    (is (false? (:switching sent)))
    (is (= [{:type "key" :key "enter"} {:type "text" :text "/p two"}]
           (second (r/speech sent {} "two"))))))

(deftest draft-extends-with-text-only
  ;; With a draft the box is taken to be open: Enter would send it.
  (let [draft (say r/initial "chat with party" "one")]
    (doseq [state [draft (r/focus draft false)]]
      (is (= [{:type "text" :text " two"}] (second (r/speech state {} "two")))))))

(deftest screenshot-uses-one-key-and-preserves-state
  (doseq [phrase ["screenshot" "take a screenshot" "take screenshot"]
          state [r/initial (say r/initial "chat with party" "a draft")]
          [cache key] [["bind CTRL-F5 SCREENSHOT" {:type "key" :key "f5" :mods ["ctrl"]}]
                       ["" {:type "key" :key "print_screen"}]]]
    (is (= [state [key]] (r/speech state (b/parse cache) phrase)))))

(def ^:private names ["Arthas" "Thrall-Silvermoon"])

(defn- hear [state & texts]
  (reduce (fn [s t] (first (r/speech s {} t identity names))) state texts))

(deftest whisper-drafts-to-a-known-name
  (doseq [[said target] [["whisper arthas" "Arthas"] ["Whisper to Arthas." "Arthas"]
                         ["whisper thrall" "Thrall-Silvermoon"]]]
    (let [[s actions] (r/speech r/initial {} said identity names)]
      (is (= [] actions) said)
      (is (= (str "/w " target " on my way")
             (:text (second (second (r/speech s {} "on my way" identity names))))) said)))
  (is (= "Whisper Thrall" (r/status (hear r/initial "whisper thrall"))) "status drops the realm")
  (testing "the target is sticky, and another channel ends it"
    (let [s (-> r/initial (hear "whisper arthas" "one") (press :pad "south"))]
      (is (= [{:type "key" :key "enter"} {:type "text" :text "/w Arthas two"}]
             (second (r/speech s {} "two" identity names))))
      (is (= [{:type "key" :key "enter"} {:type "text" :text "/g two"}]
             (second (r/speech (hear s "chat with guild") {} "two" identity names)))))))

(deftest whisper-to-an-unknown-name-does-nothing
  (let [s (hear r/initial "chat with guild")]
    (doseq [said ["whisper nobody" "whisper" "whisper arthas hello"]]
      (is (= [s []] (r/speech s {} said identity names)) said))
    (is (= [s []] (r/speech s {} "whisper arthas")) "no names known")))

(deftest whisper-leaves-an-open-draft-alone
  (let [s (hear r/initial "chat with party" "hi")
        [next actions] (r/speech s {} "whisper arthas" identity names)]
    (is (= [] actions))
    (is (:draft next))
    (is (= [{:type "text" :text " yo"}] (second (r/speech next {} "yo" identity names))))))

(deftest reply-drafts-to-the-last-whisperer
  (doseq [said ["reply" "Reply." "chat with reply" "chat with replies"]]
    (let [s (say r/initial said)]
      (is (= "reply" (:channel s)) said)
      (is (= "Reply" (r/status s)))
      (is (= [{:type "key" :key "enter"} {:type "text" :text "/r on my way"}]
             (second (r/speech s {} "on my way")))))))

(deftest a-command-phrase-drafts-one-whole-command-for-a
  (doseq [[said command] [["roll" "/roll"] ["Roll the dice." "/roll"]
                          ["reload UI" "/reload"]
                          ["guild names on" "/mimiron guildnames on"]
                          ["Mimiron guild names off" "/mimiron guildnames off"]
                          ["game link off" "/mimiron link off"] ["link on" "/mimiron link on"]
                          ["Mimiron status" "/mimiron status"]]
          state [r/initial (say r/initial "chat with guild") (say r/initial "chat with party" "pause chat")]]
    (let [[s actions] (r/speech state {} said)]
      (is (= [{:type "key" :key "enter"} {:type "text" :text command}] actions) said)
      (is (:draft s))
      (is (= (:channel state) (:channel s)) "the channel stays")
      (is (= [{:type "key" :key "enter"}] (second (r/button s :pad "south" true))) "A sends it")))
  (testing "nothing joins an open draft"
    (is (= [] (second (r/speech (say r/initial "chat with guild" "hi") {} "roll")))))
  (testing "no emotes, invites or free-form commands"
    (doseq [said ["dance" "invite arthas" "slash console gamepad" "wave"]]
      (is (= [] (second (r/speech r/initial {} said))) said)))
  (testing "the debug verbs are gone (owner ruling on issue #14)"
    (doseq [said ["mimiron probe" "probe" "mimiron focus close"]]
      (is (= [] (second (r/speech r/initial {} said))) said))))

(deftest push-to-talk-setting-is-drafted-for-a
  (doseq [[said cmd] [["push to talk dictation" "/mimiron ptt dictation"]
                      ["mimiron push to talk voice" "/mimiron ptt voice"]
                      ["ptt voice" "/mimiron ptt voice"]]]
    (is (= [{:type "key" :key "enter"} {:type "text" :text cmd}]
           (second (r/speech r/initial {} said)))
        said)))

;; Heard forms from the synthetic-speech evaluation (docs/notes/mode-switch-speech.md):
;; the trigger mostly survives, the short channel word does not.
(deftest a-misheard-channel-word-is-matched-by-sound
  (doseq [[said channel] [["Chat with gil." "guild"] ["chat with gill" "guild"] ["chat with gold" "guild"]
                          ["chat with killed" "guild"] ["chat with y'all" "yell"] ["chat with yale" "yell"]
                          ["chat with yield" "yell"] ["chat with yellen" "yell"] ["chat with ray" "raid"]
                          ["chat with rage" "raid"] ["chat with same" "say"] ["chat with safe" "say"]
                          ["Chat with C." "say"] ["chat with sick" "say"] ["chat with battleround" "battleground"]
                          ["chat with part" "party"] ["chat with replu" "reply"]]]
    (is (= channel (:channel (say r/initial said))) said)))

;; Plausible mishearings of the new words, matched by sound like the old ones.
(deftest a-misheard-new-channel-word-is-matched-by-sound
  (doseq [[said channel] [["chat with office" "officer"] ["chat with offices" "officer"]
                          ["chat with raid morning" "raid warning"] ["chat with rate warning" "raid warning"]
                          ["chat with trait" "trade"] ["chat with tray" "trade"]
                          ["chat with instant" "instance"] ["chat with instants" "instance"]]]
    (is (= channel (:channel (say r/initial said))) said)))

(deftest a-misheard-trigger-still-switches
  (doseq [[said channel] [["Check with same." "say"] ["chat would say" "say"] ["chat was sick" "say"]
                          ["chap would say" "say"] ["shut with part" "party"] ["chart with gold" "guild"]
                          ["chet with general" "general"] ["short with general" "general"]
                          ["shat with battleground" "battleground"] ["cat with gill" "guild"]]]
    (is (= channel (:channel (say r/initial said))) said)))

(deftest a-chat-line-that-merely-sounds-close-stays-a-line
  (doseq [said ["that was safe" "chat with you" "chat with someone" "chat with us"
                "check with the healer" "chat later" "can we chat" "shout if you need help"
                "chat with raid back" "red dragon on the left" "chat with the tank" "chat with me"
                "talk to me roy" "check your bags" "shout to raid" "chat with the trader"
                "chat with an officer" "chat with the traders" "chat with raid leader" "trade me"
                "looking for group" "raid warning soon" "instance is reset"
                "chat with out there"]]
    (let [[after actions] (r/speech (assoc r/initial :channel "say") {} said)]
      (is (= "say" (:channel after)) said)
      (is (seq actions) (str said " is typed as a line")))))

(deftest the-english-mode-hotwords-include-every-channel
  (is (vector? r/mode-hotwords))
  (is (<= (count r/mode-hotwords) 16))
  (is (= r/channels (map r/normalize (take (count r/channels) r/mode-hotwords))) "in D-pad order, the old channels first")
  (is (some #{"LFG"} r/mode-hotwords) "spelt as Whisper writes it")
  (testing "every hotword picks its channel"
    (doseq [[word channel] (map vector r/mode-hotwords r/channels)]
      (is (= channel (:channel (say r/initial (str "chat with " word)))) word))))

(deftest norwegian-channel-aliases
  (doseq [trigger ["sjatt med" "chatt med" "chat med"]
          [word channel] [["si" "say"] ["sei" "say"] ["gruppe" "party"]
                          ["parti" "party"] ["laug" "guild"]]]
    (is (= channel (:channel (say r/initial (str trigger " " word)))))))

(deftest language-commands-only-change-session-state
  (doseq [[language phrases] [["no" ["chat in norwegian" "chat på norsk" "chat in norweigan" "chatt på norsk" "chat i norsk" "chat på bokmål" "chat in bokmål"]]
                              ["en" ["chat in english" "chat på engelsk" "chat in inglish" "chat på englesk" "chat i engelsk"]]]
          phrase phrases]
    (let [before (assoc r/initial :channel "party" :draft true)
          [after actions] (r/speech before {} phrase)]
      (is (= language (get-in after [:language-overrides "party"])) phrase)
      (is (:draft after))
      (is (seq (r/status after)))
      (is (= [] actions))))
  (doseq [phrase ["chat in norwegian" "chat in english"]]
    (is (= (assoc r/initial :notice "Pick a channel first") (say r/initial phrase))))
  (is (= {"party" "en"}
         (:language-overrides (say r/initial "chat with party" "chat in english" "stop chat")))))

(deftest whole-english-commands-prime-dictation
  (doseq [phrase ["chat with say" "switch channel" "chat in english" "chat in norwegian"]]
    (is (some #{phrase} r/norwegian-mode-hotwords))))

(deftest language-switches-only-the-selected-channel
  (let [before (assoc r/initial :channel "guild" :language-overrides {"party" "en"})
        [after actions] (r/speech before {} "chat på norsk")]
    (is (= {"party" "en" "guild" "no"} (:language-overrides after)))
    (is (= "guild" (:channel after)))
    (is (= [] actions)))
  (doseq [phrase ["chat in english tomorrow" "we chat på norsk" "speak english"]]
    (let [[after actions] (r/speech (assoc r/initial :channel "say") {} phrase)]
      (is (nil? (:language-overrides after)))
      (is (= (str "/s " phrase) (:text (second actions)))))))

(deftest norwegian-pronouns-and-sentences-stay-dictation
  (doseq [phrase (concat (map #(str "chatt med " %)
                             ["deg" "dem" "meg" "oss" "ham" "henne" "han" "hun"
                              "noen" "alle" "dere" "den" "det" "venner"])
                        ["si hei til dem" "sei hei til dem"])]
    (let [[after actions] (r/speech (assoc r/initial :channel "party") {} phrase)]
      (is (= "party" (:channel after)) phrase)
      (is (= (str "/p " phrase) (:text (second actions))) phrase))))

(deftest type-drafts-verbatim-and-one-a-sends-once
  (doseq [state [r/initial (assoc r/initial :channel "guild")
                 (assoc r/initial :auction true)]
          words ["hello" "Hello, Ægir!" "/run harmless text"]]
    (let [[draft actions] (r/speech state {} (str "type " words))
          [sent send] (r/button draft :pad "south" true)]
      (is (= [{:type "key" :key "enter"}
              {:type "text" :text (str "/mimiron fill " words)}] actions))
      (is (= [{:type "key" :key "enter"}] send))
      (is (= [] (second (r/button sent :pad "south" false))))
      (is (= [] (second (r/button sent :pad "south" true))))
      (let [[refused actions] (r/speech draft {} "type replacement")]
        (is (empty? actions))
        (is (= "text fill refused" (:notice refused))))
      (is (false? (:draft (first (r/button draft :pad "east" true)))))
      (is (not-any? #(= words %) (vals draft)))))
  (doseq [said ["type" "type   " "type hello\n/run nope" "type hello\rthere"]]
    (is (= [] (second (r/speech r/initial {} said))))))

(deftest fill-like-chat-falls-through
  (doseq [phrase ["trade gold for mats" "mail subject" "stack split apples"
                 "vendor quantity please"]]
    (is (= (str "/2 " phrase)
           (:text (second (second (r/speech (assoc r/initial :channel "trade") {} phrase)))))))
  (doseq [phrase ["type hello"]]
    (is (str/includes? (:text (second (second (r/speech r/initial {} phrase)))) "mimiron"))))

(deftest punctuated-channel-commands-win-over-type-fills
  (doseq [text ["type, chat with type, say" "Chat with say." "'Chat with say.'" "type chat with say"
                "...type, Chat with say!" "type chat with type say"]
          state [r/initial (assoc r/initial :channel "guild")
                 (assoc r/initial :channel "guild" :draft true)]]
    (let [[after actions] (r/speech state {} text)]
      (is (= "say" (:channel after)) text)
      (is (= (:draft state) (:draft after)) text)
      (is (= [] actions) text)))
  (let [[after actions] (r/speech r/initial {} "type, Hello, friend!")]
    (is (:draft after))
    (is (= [{:type "key" :key "enter"}
            {:type "text" :text "/mimiron fill Hello, friend!"}] actions))))

(deftest cancel-versus-send-then-next-dictation-is-fresh
  (let [drafted (say r/initial "chat with guild" "hello")]
    (testing "B cancels: no Enter, draft gone, east released to the game"
      (doseq [via [:pad :request]]
        (let [[s actions] (r/button drafted via "east" true)]
          (is (false? (:draft s)))
          (is (not-any? #(= "enter" (:key %)) actions))
          (is (not-any? #(= "text" (:type %)) actions))
          (is (= 1 (count (filter #(= "escape" (:key %)) actions))) "one B, one cancel")
          (is (not (some #{"east"} (r/overrides s))))
          (is (= [] (second (r/button s via "east" true))) "a second B does nothing")
          (testing "the next dictation opens the box afresh, never appends"
            (let [[s2 next-actions] (r/speech s {} "again")]
              (is (true? (:draft s2)))
              (is (= [{:type "key" :key "enter"} {:type "text" :text "/g again"}] next-actions)))))))
    (testing "A sends: Enter once, draft gone, next dictation also fresh"
      (let [[s actions] (r/button drafted :pad "south" true)]
        (is (= [{:type "key" :key "enter"}] actions))
        (is (false? (:draft s)))
        (is (= [{:type "key" :key "enter"} {:type "text" :text "/g again"}]
               (second (r/speech s {} "again"))))))
    (testing "a draft stays unsent until A: B never sends"
      (is (not-any? #(= "enter" (:key %)) (second (r/button drafted :request "east" true)))))))

(deftest a-draft-whose-box-lost-focus-is-dropped-so-words-never-reach-the-game
  (let [[drafted] (r/speech (assoc r/initial :channel "guild") {} "hello")
        focused {:chat true :chat-focus true}
        lost {:chat true :chat-focus false}]
    (is (true? (:draft drafted)))
    (testing "before the box was seen focused, a lagging flag changes nothing"
      (is (= drafted (r/chat-focus drafted lost))))
    (let [held (r/chat-focus drafted focused)]
      (is (true? (:draft held)) "still focused: still a draft")
      (is (some #{"east"} (r/overrides held)))
      (testing "focus lost: no draft, B released, next dictation opens the box"
        (let [gone (r/chat-focus held lost)]
          (is (false? (:draft gone)))
          (is (not-any? #{"east" "south"} (r/overrides gone)))
          (is (= [{:type "key" :key "enter"} {:type "text" :text "/g again"}]
                 (second (r/speech gone {} "again")))
              "never ' again' typed as keystrokes into the world")))
      (testing "a draft that persists with focus is not touched, and the mark is per draft"
        (is (= (:draft held) (:draft (r/chat-focus held focused))))
        (let [[sent] (r/button held :pad "south" true)
              [again] (r/speech sent {} "again")]
          (is (false? (:draft sent)))
          (is (nil? (:draft-focus (r/chat-focus sent lost))))
          (is (not (:draft-focus sent)) "A ends the draft and its mark")
          (is (not (:draft-focus (first (r/button held :request "east" true)))))
          (is (true? (:draft again)))
          (is (not (:draft-focus again)) "a new draft starts unseen, with no frame between")
          (is (true? (:draft (r/chat-focus again lost)))
              "the race: a fresh draft survives one unfocused frame after a send"))))
    (testing "no draft: nothing to drop"
      (is (false? (:draft (r/chat-focus r/initial lost)))))
    (testing "a stop phrase drops the mark but keeps the draft"
      (let [[stopped] (r/speech (r/chat-focus drafted focused) {} "stop chat")]
        (is (true? (:draft stopped)))
        (is (not (:draft-focus stopped)) "must be seen focused again before it can be dropped")
        (is (true? (:draft (r/chat-focus stopped lost))))))))

(deftest an-unseen-draft-is-dropped-after-four-new-unfocused-draws-only-if-the-addon-reports-focus
  (let [[drafted] (r/speech (assoc r/initial :channel "guild") {} "hello")
        focused {:chat true :chat-focus true :revision 0}
        lost (fn [rev] {:chat true :chat-focus false :revision rev})
        ;; n new draws: revisions 1..n
        run (fn [state n] (reduce (fn [s rev] (r/chat-focus s (lost rev))) state (range 1 (inc n))))
        ;; the same strip sampled n times
        stale (fn [state rev n] (reduce (fn [s _] (r/chat-focus s (lost rev))) state (range n)))]
    (testing "an older add-on never reports focus: the draft is never dropped"
      (is (true? (:draft (run drafted 50)))))
    (testing "the add-on has shown focus true once this session"
      (let [seen (r/chat-focus (assoc drafted :draft false) focused)
            [fresh] (r/speech seen {} "hello")]
        (is (true? (:focus-reports seen)))
        (is (not (:draft-focus fresh)) "a new draft starts unseen")
        (is (true? (:draft (run fresh 3))) "three new draws: kept")
        (is (false? (:draft (run fresh 4))) "the fourth drops it")
        (is (true? (:draft (stale fresh 0 500))) "one stale strip sampled many times neither counts nor drops")
        (is (true? (:draft (-> fresh (run 3) (stale 3 500)))) "a hitch mid-count keeps the count and the draft")
        (is (false? (:draft (-> fresh (run 3) (stale 3 500) (r/chat-focus (lost 4))))) "the next new draw drops it")
        (is (nil? (:draft-unseen (r/chat-focus (run fresh 3) focused))) "a focused frame ends the count")
        (is (not-any? #{"east" "south"} (r/overrides (run fresh 4))))
        (is (true? (:draft (reduce (fn [s _] (r/chat-focus s {:chat true :chat-focus false})) (run fresh 3) (range 10))))
            "frames with no revision never count")
        (let [[stop] (r/speech (run fresh 3) {} "stop chat")
              again (fn [s] (r/chat-focus s (lost 3)))]
          (is (= 3 (:frame-rev stop)) "a stop phrase keeps the last revision seen")
          (is (zero? (:draft-unseen (again stop))) "a repeat of that strip is not a new draw"))))))
