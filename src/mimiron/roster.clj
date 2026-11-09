(ns mimiron.roster
  "Opt-in guild member names from the add-on's SavedVariables, to prime dictation.
  Read only when the player turned `/mimiron guildnames on`; held in memory,
  never logged, never written. Refreshes only when WoW writes the file (/reload or logout)."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]))

(defn parse
  "Names from Mimiron.lua text, or [] unless the guildnames toggle is on."
  [text]
  (if (re-find #"\[\"guildnames\"\]\s*=\s*true" text)
    (if-let [[_ block] (re-find #"(?s)\[\"roster\"\]\s*=\s*\{(.*?)\}" text)]
      (vec (map second (re-seq #"\"([^\"\\]+)\"" block)))
      [])
    []))

(defn load-roster
  "Names from the newest account's Mimiron.lua under the WTF root; [] when absent or off."
  [wtf-root]
  (try
    (let [files (->> (when wtf-root (.listFiles (io/file wtf-root "Account")))
                     (map #(io/file % "SavedVariables" "Mimiron.lua"))
                     (filter #(.isFile ^java.io.File %))
                     (sort-by (juxt #(- (.lastModified ^java.io.File %))
                                    #(.getPath ^java.io.File %))))]
      (if-let [f (first files)] (parse (slurp f)) []))
    (catch java.io.IOException _ [])))

(defn hotwords
  "At most `limit` names for tehuti's per-plugin dictation hotwords."
  [names limit]
  (vec (take limit (distinct names))))
