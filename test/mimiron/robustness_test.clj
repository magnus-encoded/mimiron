(ns mimiron.robustness-test
  (:require [clojure.test :refer [deftest is]]
            [clojure.test.check :as tc]
            [clojure.test.check.generators :as gen]
            [clojure.test.check.properties :as prop]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [jsonista.core :as json]
            [mimiron.main :as main]
            [mimiron.router :as router]
            [mimiron.fill :as fill]
            [mimiron.bindings :as bindings]))

(defn- wire [lines]
  (let [err (java.io.StringWriter.) world (atom nil)
        out (with-out-str (binding [*err* err] (reset! world (main/run lines {}))))]
    {:world @world :err (str err)
     :messages (mapv #(json/read-value % (json/object-mapper {:decode-key-fn true}))
                     (remove str/blank? (str/split-lines out)))}))

(defn- game-actions [messages]
  (mapcat #(or (get-in % [:params :actions])
               (when (vector? (:result %)) (:result %))) messages))

(deftest malformed-wire-is-inert-and-recovers
  (let [bad ["" "{" "null" "[]" "true" "42" "\"private-o15\""
             "{\"method\":\"private-o15\",\"params\":{}}"
             "{\"method\":\"speech\",\"params\":{\"text\":false}}"
             "{\"method\":\"pad_input\",\"params\":{\"button\":\"south\",\"state\":true}}"]
        result (wire (concat bad [(json/write-value-as-string {:id 9 :method "initialize" :params {}})]))]
    (is (:ready (:world result)))
    (is (empty? (game-actions (:messages result))))
    (is (not (str/includes? (:err result) "private-o15")))))

(deftest generated-invalid-params-never-act
  (let [result (tc/quick-check
                200
                (prop/for-all [params (gen/one-of [gen/int gen/boolean (gen/vector gen/int)])]
                  (let [r (wire (map json/write-value-as-string
                                     [{:method "focus" :params {:app_id "steam_proton" :title main/game-title}}
                                      {:id 1 :method "speech" :params params}
                                      {:id 2 :method "pad_input" :params params}]))]
                    (empty? (game-actions (:messages r))))) :seed 20261206)]
    (is (:pass? result) (pr-str (select-keys result [:seed :num-tests :shrunk])))))

(deftest unknown-focus-and-non-player-events-never-act
  (doseq [app ["" "unknown" "firefox" "steam_proton-other"]]
    (let [r (wire (map json/write-value-as-string
                       [{:method "focus" :params {:app_id app :title main/game-title}}
                        {:method "speech" :params {:text "open bags"}}
                        {:method "pad_input" :params {:button "south" :state "pressed"}}]))]
      (is (false? (:game (:world r))))
      (is (empty? (game-actions (:messages r))))))
  (let [draft (assoc router/initial :draft true)]
    (doseq [pressed [nil 0 "pressed" :pressed [] {}]]
      (is (= [draft []] (router/button draft :pad "south" pressed))))
    (is (= [draft []] (router/button draft :unknown "east" true)))))

(deftest malformed-direct-speech-and-fill-are-refused
  (doseq [text [nil 0 false [] {}]]
    (is (= [router/initial []] (router/speech router/initial {} text)))
    (is (nil? (fill/prepare text)))))

(deftest absurd-speech-stays-inert
  (doseq [text [(apply str (repeat 60000 "!"))
                (str "type " (apply str (repeat 30000 "x ")))
                (str "type " (apply str (repeat 60000 "9")) " gold")
                (apply str (repeat 30000 "漢"))]]
    (is (empty? (second (router/speech router/initial {} text))))))

(deftest missing-and-corrupt-bindings-are-safe
  (let [dir (.toFile (java.nio.file.Files/createTempDirectory "mimiron-o15" (make-array java.nio.file.attribute.FileAttribute 0)))
        file (io/file dir "bindings-cache.wtf")]
    (try
      (is (= {} (bindings/load-bindings nil (.getPath file))))
      (doseq [text ["" "not a binding\n\u0000\ufffd" "bind CTRL- INVALID!" (apply str (repeat (inc bindings/max-cache-bytes) "x"))]]
        (spit file text)
        (let [bound (bindings/load-bindings nil (.getPath file))]
          (is (= {} bound))
          (is (empty? (second (router/speech router/initial bound "open currency"))))))
      (let [watch (bindings/watcher (constantly file))]
        (spit file "bind F9 TOGGLECURRENCY")
        (is (= {"F9" "TOGGLECURRENCY"} (watch)))
        (.delete file)
        (is (= {} (watch))))
      (finally (.delete file) (.delete dir)))))

(deftest generated-speech-and-fill-never-throw
  (let [result (tc/quick-check
                300
                (prop/for-all [text gen/string]
                  (let [[after actions] (router/speech router/initial {} text)
                        prepared (fill/prepare text)]
                    (and (map? after) (vector? actions)
                         (or (nil? prepared) (string? prepared)))))
                :seed 20261207)]
    (is (:pass? result) (pr-str (select-keys result [:seed :num-tests :shrunk])))))
