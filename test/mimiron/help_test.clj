(ns mimiron.help-test
  (:require [clojure.test :refer [deftest is]]
            [clojure.java.shell :as sh]
            [clojure.string :as str]
            [mimiron.bindings :as bindings]
            [mimiron.help :as help]
            [mimiron.router :as router]
            [mimiron.mail :as mail]
            [mimiron.quantity :as quantity]))

(deftest committed-help-is-current
  (is (= (help/render) (slurp "addon/Mimiron/Help.lua"))
      "Regenerate with clojure -M -m mimiron.help"))

(deftest generation-follows-the-bindings
  (with-redefs [router/voice-action-bindings {"new phrase" "NEW_ACTION"}]
    (is (str/includes? (help/render) "new phrase")))
  (doseq [[mode buttons] router/pad-bindings]
    (is (= (set (keys buttons))
           (set (router/overrides (assoc router/initial (keyword mode) true))))))
  (doseq [field mail/fields]
    (is (some #(= (str "mail " field " <value>") (second %)) (router/help-rows))))
  (doseq [phrase (keys quantity/targets)]
    (is (some #(= (str phrase " <number>") (second %)) (router/help-rows)))))

(deftest help-uses-only-a-players-binding
  (doseq [phrase ["mimiron help" "mimiron hjelp"]]
    (is (= [{:type "key" :key "f12" :mods ["ctrl" "shift"]}]
           (second (router/speech router/initial {} phrase))) "the default key works unbound")
    (is (= [{:type "key" :key "f8"}]
           (second (router/speech router/initial {"F8" "MIMIRON_HELP"} phrase))))
    (doseq [key ["ENTER" "ESCAPE"]]
      (is (= [] (second (router/speech router/initial {key "MIMIRON_HELP"} phrase)))))
    (is (= [] (second (router/speech (assoc router/initial :draft true)
                                     {"F8" "MIMIRON_HELP"} phrase))))))

(deftest addon-help-behavior
  (if-let [exe (try (when (zero? (:exit (sh/sh "lua5.1" "-v"))) "lua5.1")
                   (catch java.io.IOException _ nil))]
    (let [result (sh/sh exe "test/fixtures/help-panel.lua")]
      (is (zero? (:exit result)) (str (:out result) (:err result))))
    (is true "Lua fixture runs on the CI test machine when Lua is installed"))
  (let [toc (slurp "addon/Mimiron/Mimiron.toc")]
    (doseq [file ["Help.lua" "HelpPanel.lua"]]
      (is (str/includes? toc file)))
    (is (not (str/includes? toc "Bindings.xml")) "no key binding menu entry")))

(deftest the-help-key-is-the-generated-one
  (is (str/includes? (slurp "addon/Mimiron/Help.lua")
                     (str "MimironHelpKey = \"" (bindings/default-keys "MIMIRON_HELP") "\""))))

(deftest every-line-is-short-enough-for-two-lines
  (doseq [[_ text] (help/lines)]
    (is (<= (count text) 150) text)))
