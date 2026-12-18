(ns mimiron.outcomes
  "Opt-in local voice outcome counter: appends one JSON line per speech event
  (timestamp, outcome enum, intent category enum) only while the flag file exists.
  Never accepts or writes transcript text, app data, or channel content."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [jsonista.core :as json])
  (:import [java.io File]))

(set! *warn-on-reflection* true)

(def outcomes #{"matched" "unmatched" "refused"})
(def categories #{"channel" "fill" "action" "panel" "other"})

(defn state-dir
  "Mimiron's XDG state directory ($XDG_STATE_HOME/mimiron or ~/.local/state/mimiron)."
  ^File []
  (let [xdg (System/getenv "XDG_STATE_HOME")
        base (if (and xdg (not (str/blank? xdg)))
               (io/file xdg)
               (io/file (System/getProperty "user.home") ".local" "state"))]
    (io/file base "mimiron")))

(defn default-flag-file ^File []
  (io/file (state-dir) "voice-outcomes.enabled"))

(defn default-log-file ^File []
  (io/file (state-dir) "voice-outcomes.jsonl"))

(defn default-config
  "Default opt-in flag and output paths under XDG_STATE_HOME."
  []
  {:flag-file (default-flag-file)
   :log-file (default-log-file)})

(defn format-line
  "Formats one outcome record as a JSONL line containing only closed-set enums
  and a Unix millisecond timestamp."
  [time-unix-ms outcome category]
  (let [o (if (contains? outcomes outcome) outcome "unmatched")
        c (if (contains? categories category) category "other")]
    (str (json/write-value-as-string {:time_unix_ms (long time-unix-ms)
                                      :outcome o
                                      :category c})
         "\n")))

(defn record!
  "Appends one outcome line when `:flag-file` exists; no-op when absent.
  Creates `:log-file` with owner-only permissions (0600) on first write.
  Propagates I/O or permission failures to the caller."
  [{:keys [flag-file log-file]} time-unix-ms outcome category]
  (when (and flag-file log-file)
    (let [^File flag (io/file flag-file)]
      (when (.exists flag)
        (let [^File f (io/file log-file)]
          (when-not (.exists f)
            (when-let [^File parent (.getParentFile f)]
              (.mkdirs parent))
            (.createNewFile f)
            (.setReadable f false false)
            (.setReadable f true true)
            (.setWritable f false false)
            (.setWritable f true true))
          (spit f (format-line time-unix-ms outcome category) :append true))))))
