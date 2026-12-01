(ns mimiron.help
  "Generate the add-on's static help vocabulary: clojure -M -m mimiron.help."
  (:require [clojure.string :as str]
            [mimiron.bindings :as bindings]
            [mimiron.router :as router]))

(defn lua-string [s]
  (str "\"" (-> s (str/replace "\\" "\\\\") (str/replace "\"" "\\\"")
                  (str/replace "\n" "\\n") (str/replace "\r" "\\r")) "\""))

(def ^:private preferred
  "Phrases shown in place of their synonyms."
  #{"switch channel" "stop chat" "pause chat" "resume chat"})

(defn- rep
  "The one phrase that stands for a set of synonyms: a preferred one, else the shortest."
  [phrases]
  (or (first (filter preferred (sort phrases)))
      (first (sort-by (juxt count identity) phrases))))

(def ^:private pad-names
  {"dpad_up" "D-pad up" "dpad_down" "D-pad down" "dpad_left" "D-pad left"
   "dpad_right" "D-pad right" "south" "A" "east" "B" "west" "X" "north" "Y"
   "start" "Start" "back" "Back" "left_bumper" "Left bumper" "right_bumper" "Right bumper"})

(defn- key-label
  "CTRL-SHIFT-F12 as Ctrl+Shift+F12."
  [k]
  (str/join "+" (map str/capitalize (str/split k #"-"))))

(defn- by-effect
  "[[effect [phrase ...]] ...] with effects in first-appearance order."
  [rows]
  (for [effect (distinct (map #(nth % 2) rows))]
    [effect (map second (filter #(= effect (nth % 2)) rows))]))

(defn- joined [items] (str/join ", " items))

(defn lines
  "The panel's lines as [group text]: one line per group of synonyms, in group order. Everything
  comes from the router's vocabulary; no player names, field values or message content."
  []
  (let [rows (distinct (router/help-rows))
        in (fn [group] (filter #(= group (first %)) rows))
        actions (filter #(re-matches #"[A-Z0-9_]+" (nth % 2)) (in "voice"))
        help-phrases (map second (filter #(= "MIMIRON_HELP" (nth % 2)) actions))
        others (remove #(= "MIMIRON_HELP" (nth % 2)) actions)
        windows (filter #(str/starts-with? (second %) "open ") others)
        plain (remove #(str/starts-with? (second %) "open ") others)
        window-names (->> (by-effect windows)
                          (map (fn [[_ phrases]] (rep (map #(subs % 5) phrases))))
                          sort)
        plain-names (sort (map (fn [[_ phrases]] (rep phrases)) (by-effect plain)))
        commands (->> (in "voice")
                      (filter #(str/starts-with? (nth % 2) "Draft /"))
                      by-effect
                      (map (fn [[_ phrases]] (rep phrases)))
                      sort)
        typed (filter #(str/starts-with? (second %) "type ") (in "voice"))
        chat-names (->> (in "channels")
                        (filter #(str/starts-with? (second %) "chat with "))
                        (map #(subs (second %) 10)))
        mode-effects ["Stop chat" "Pause dictation" "Resume dictation"
                      "Choose channel with D-pad" "Dictate English in this channel"
                      "Dictate Norwegian in this channel"]
        mode-phrases (into {} (by-effect (in "modes")))
        mode-names (for [effect mode-effects :when (mode-phrases effect)]
                     (rep (mode-phrases effect)))
        pad (fn [group]
              (for [[effect buttons] (by-effect (in group))]
                [group (str (str/join " or " (map #(get pad-names % %) buttons)) ": " effect)]))
        single (fn [group] (for [[_ phrase effect] (in group)] [group (str phrase ": " effect)]))
        auction-rows (in "auction")
        fills (filter #(str/starts-with? (nth % 2) "Draft") auction-rows)
        controls (remove #(str/starts-with? (nth % 2) "Draft") auction-rows)
        first-phrases (fn [rs] (map (fn [[_ phrases]] (first phrases)) (by-effect rs)))
        mail-fields (map #(second (str/split (second %) #" ")) (in "mail"))]
    (vec
     (concat
      (when (seq help-phrases)
        [["voice" (str (rep help-phrases) ": show or hide this help ("
                       (key-label (bindings/default-keys "MIMIRON_HELP")) ")")]])
      (when (seq window-names)
        [["voice" (str "open <window>: " (joined window-names))]])
      (when (seq plain-names)
        [["voice" (joined plain-names)]])
      (when (seq commands)
        [["voice" (str "commands (A confirms): " (joined commands))]])
      (for [[_ phrase effect] typed] ["voice" (str phrase ": " effect)])
      (when (seq chat-names)
        [["channels" (str "chat with <channel>: " (joined chat-names))]])
      (for [[_ phrase effect] (in "channels") :when (str/starts-with? phrase "whisper")]
        ["channels" (str phrase ": " effect)])
      (when (seq mode-names)
        [["modes" (str "chat control: " (joined mode-names))]])
      (pad "switching")
      (pad "draft")
      (when (seq mail-fields)
        [["mail" (str "mail <field> <value>: " (joined mail-fields)
                      "; A confirms, never sends mail")]])
      (single "trade")
      (single "merchant")
      (single "stack-split")
      (when (seq fills)
        [["auction" (str "auction: " (joined (first-phrases fills)) "; A confirms")]])
      (when (seq controls)
        [["auction" (str (joined (first-phrases controls))
                         ": show these phrases, or leave auction mode")]])))))

(defn render []
  (str "-- Generated by clojure -M -m mimiron.help; do not edit.\n"
       "MimironHelpKey = " (lua-string (bindings/default-keys "MIMIRON_HELP")) "\n"
       "MimironHelpRows = {\n"
       (apply str (for [row (lines)]
                    (str "    {" (str/join ", " (map lua-string row)) "},\n")))
       "}\n"))

(defn -main [& _]
  (spit "addon/Mimiron/Help.lua" (render)))
