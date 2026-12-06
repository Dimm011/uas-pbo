#!/bin/sh
set -e
mkdir -p out out/web lib
javac -d out $(find src -name "*.java")
cp web/index.html out/web/index.html
case "$1" in
  test)
    java -cp "out:lib/*" smartfood.test.TestRunner
    java -cp "out:lib/*" smartfood.test.WebApiTest
    java -cp "out:lib/*" smartfood.test.DesktopUiTest
    ;;
  desktop) java -cp "out:lib/*" smartfood.ui.SmartFoodDesktopApp ;;
  demo)    java -cp "out:lib/*" smartfood.app.Main demo ;;
  cli)     java -cp "out:lib/*" smartfood.app.Main ;;
  *)       java -cp "out:lib/*" smartfood.web.SmartFoodWebApp ;;
esac
