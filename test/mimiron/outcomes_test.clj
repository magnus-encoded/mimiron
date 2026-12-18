(ns mimiron.outcomes-test
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [jsonista.core :as json]
            [mimiron.main :as main]
            [mimiron.outcomes :as outcomes])
  (:import [java.io File]
           [java.nio.file Files]
           [java.nio.file.attribute FileAttribute]))

(def ^:private mapper (json/object-mapper {:decode-key-fn true}))

(def ^:private init
  {:id 0 :method "initialize" :params {:protocol_version 0 :encoding "json" :core_version "0"}})

(def ^:private wow
  {:method "focus" :params {:app_id "steam_proton" :title "World of Warcraft"}})

(def ^:private browser
  {:method "focus" :params {:app_id "firefox" :title "Secret Browser Tab"}})

(defn- temp-dir ^File []
  (.toFile (Files/createTempDirectory "mimiron-outcomes-test" (make-array FileAttribute 0))))

(defn- delete-tree [^File f]
  (when (.isDirectory f)
    (doseq [^File child (.listFiles f)]
      (delete-tree child)))
  (.delete f))

(defn- run-messages [opts messages]
  (let [lines (map #(json/write-value-as-string (assoc % :jsonrpc "2.0")) messages)]
    (with-out-str
      (binding [*err* (java.io.StringWriter.)]
        (main/run lines {} identity [] opts)))))

(deftest off-by-default-writes-nothing
  (let [dir (temp-dir)
        flag (io/file dir "voice-outcomes.enabled")
        log (io/file dir "nested" "voice-outcomes.jsonl")]
    (try
      (run-messages {:outcomes {:flag-file flag :log-file log}
                     :clock (constantly 1700000000000)}
                    [init wow
                     {:id 1 :method "speech" :params {:text "open map"}}
                     {:id 2 :method "speech" :params {:text "chat with party"}}
                     {:id 3 :method "speech" :params {:text "hello world"}}
                     {:id 4 :method "speech" :params {:text "unknown phrase"}}])
      (is (not (.exists log)) "no log file created when flag file is absent")
      (is (not (.exists (.getParentFile log))) "no parent dir created when flag file is absent")
      (finally
        (delete-tree dir)))))

(deftest enabled-writes-only-enums-and-never-content
  (let [dir (temp-dir)
        flag (io/file dir "voice-outcomes.enabled")
        log (io/file dir "voice-outcomes.jsonl")
        now (atom 1700000000000)
        tick #(swap! now + 1000)]
    (try
      (.createNewFile flag)
      (run-messages {:outcomes {:flag-file flag :log-file log}
                     :clock tick}
                    [init
                     ;; Outside WoW: inert, must write nothing even when enabled.
                     browser
                     {:id 1 :method "speech" :params {:text "OUTSIDE_WOW_SECRET_111"}}
                     ;; Inside WoW: exercise every outcome and category.
                     wow
                     {:id 2 :method "speech" :params {:text "banana SECRET_UNMATCHED_222"}}
                     {:id 3 :method "speech" :params {:text "open map"}}
                     {:id 4 :method "speech" :params {:text "take screenshot"}}
                     {:id 5 :method "speech" :params {:text "whisper SECRET_NOBODY_333"}}
                     {:id 6 :method "speech" :params {:text "chat with party"}}
                     {:id 7 :method "speech" :params {:text "SECRET_CHAT_CONTENT_444"}}
                     ;; Draft is now open: fill and panel are refused.
                     {:id 8 :method "speech" :params {:text "type SECRET_FILL_555"}}
                     {:id 9 :method "speech" :params {:text "open bags"}}
                     ;; Cancel draft, then fill succeeds.
                     {:method "pad_input" :params {:button "east" :state "pressed"}}
                     {:id 10 :method "speech" :params {:text "type SECRET_FILL_666"}}])
      (is (.exists log) "log file created when flag file exists")
      (let [raw (slurp log)
            rows (->> (str/split-lines raw)
                      (remove str/blank?)
                      (mapv #(json/read-value % mapper)))]
        (testing "no transcript text, app data, or channel content is ever written"
          (doseq [forbidden ["OUTSIDE_WOW_SECRET_111"
                             "SECRET_UNMATCHED_222"
                             "SECRET_NOBODY_333"
                             "SECRET_CHAT_CONTENT_444"
                             "SECRET_FILL_555"
                             "SECRET_FILL_666"
                             "steam_proton"
                             "World of Warcraft"
                             "firefox"
                             "Secret Browser Tab"
                             "party"
                             "open map"
                             "screenshot"
                             "whisper"
                             "bags"]]
            (is (not (str/includes? raw forbidden))
                (str "forbidden string leaked to outcomes log: " forbidden))))

        (testing "every row has exact closed-set schema"
          (is (= 9 (count rows)))
          (doseq [row rows]
            (is (= #{:time_unix_ms :outcome :category} (set (keys row))))
            (is (integer? (:time_unix_ms row)))
            (is (contains? outcomes/outcomes (:outcome row)))
            (is (contains? outcomes/categories (:category row)))))

        (testing "outcomes and categories match each routed speech event"
          (is (= [["unmatched" "other"]
                  ["matched" "panel"]
                  ["matched" "action"]
                  ["unmatched" "channel"]
                  ["matched" "channel"]
                  ["matched" "channel"]
                  ["refused" "fill"]
                  ["refused" "panel"]
                  ["matched" "fill"]]
                 (mapv (juxt :outcome :category) rows)))))
      (finally
        (delete-tree dir)))))

(deftest format-line-coerces-arbitrary-strings-to-closed-enums
  (let [line (outcomes/format-line 12345 "SECRET_TEXT" "SECRET_CHANNEL")
        parsed (json/read-value (str/trim line) mapper)]
    (is (not (str/includes? line "SECRET")))
    (is (= {:time_unix_ms 12345 :outcome "unmatched" :category "other"} parsed))))

(deftest record-failure-reports-error-and-preserves-routing
  (let [dir (temp-dir)
        flag (io/file dir "voice-outcomes.enabled")
        ;; Existing directory as log-file deterministically triggers an I/O failure even as root.
        log (io/file dir "voice-outcomes.jsonl")
        err (java.io.StringWriter.)
        messages [init wow
                  {:id 1 :method "speech" :params {:text "open map"}}
                  {:id 2 :method "speech" :params {:text "chat with party"}}
                  {:id 3 :method "speech" :params {:text "SECRET_FAILURE_TEXT_999"}}]
        lines (map #(json/write-value-as-string (assoc % :jsonrpc "2.0")) messages)]
    (try
      (.createNewFile flag)
      (.mkdir log)
      (let [out (with-out-str
                  (binding [*err* err]
                    (main/run lines {} identity []
                              {:outcomes {:flag-file flag :log-file log}
                               :clock (constantly 1700000000000)})))
            out-msgs (->> (str/split-lines out)
                          (remove str/blank?)
                          (mapv #(json/read-value % mapper)))
            err-str (str err)
            err-lines (->> (str/split-lines err-str)
                           (remove str/blank?)
                           vec)]
        (is (= 3 (count err-lines)) "each failed outcome write logs one error line")
        (is (every? #(re-matches #"mimiron: error \w+ method speech length 0" %) err-lines)
            "error log includes only exception class name and method")
        (is (not (str/includes? err-str "SECRET_FAILURE_TEXT_999")))
        (is (not (str/includes? err-str (.getPath log))))
        (is (some #(= {:type "text" :text "/p SECRET_FAILURE_TEXT_999"} (get-in % [:result 1]))
                  out-msgs)
            "outcome write failure does not drop routed game actions"))
      (finally
        (delete-tree dir)))))
