(ns mimiron.fill-test
  (:require [clojure.test :refer [deftest is]]
            [mimiron.fill :as fill]
            [mimiron.router :as router]))

(deftest spoken-numbers
  (doseq [[said expected] [["zero" "0"] ["twenty five" "25"]
                          ["25" "25"] ["twenty 5" "25"]
                          ["2 hundred thirty 4" "234"]
                          ["two hundred fourteen thousand seven hundred forty eight" "214748"]
                          ["214 thousand 748" "214748"]]]
    (is (= expected (fill/prepare said)) said)))

(deftest money-orders-and-cap
  (doseq [parts [["25 gold" "thirty silver" "4 copper"]
                ["twenty five gold" "30 silver" "four copper"]]
          order [[0 1 2] [0 2 1] [1 0 2] [1 2 0] [2 0 1] [2 1 0]]]
    (is (= "25 gold 30 silver 4 copper"
           (fill/prepare (clojure.string/join " " (map parts order))))))
  (is (= "214748 gold 36 silver 47 copper"
         (fill/prepare "214748 gold 36 silver 47 copper"))))

(deftest invalid-numbers-never-draft
  (doseq [said ["twenty nonsense" "one two" "one hundred hundred" "1.5"
                "-1" "25 gold garbage" "100 silver" "1 gold 2 gold"
                "gold" "214748 gold 36 silver 48 copper" "214749 gold"
                "999999999999999999999999"]]
    (is (nil? (fill/prepare said)) said)
    (let [[state actions] (router/speech router/initial {} (str "type " said))]
      (is (empty? actions) said)
      (is (= "Fill refused" (:notice state)) said)
      (is (not (:draft state)) said))))

(deftest parsed-fill-still-needs-a
  (doseq [[said expected] [["twenty five" "25"]
                          ["30 silver 25 gold" "25 gold 30 silver 0 copper"]]]
    (let [[draft actions] (router/speech router/initial {} (str "type " said))]
      (is (= [{:type "key" :key "enter"}
              {:type "text" :text (str "/mimiron fill " expected)}] actions))
      (is (= [{:type "key" :key "enter"}]
             (second (router/button draft :pad "south" true)))))))
