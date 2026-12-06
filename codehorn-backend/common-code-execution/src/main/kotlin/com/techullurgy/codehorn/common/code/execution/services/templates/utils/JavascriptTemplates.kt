package com.techullurgy.codehorn.common.code.execution.services.templates.utils

object JavascriptTemplates {
    const val UTILS = """
        class MainUtils {
          static inputMap = {};
          static lineIndex = 1;

          static async readFromFileAndSaveInMap(fileName) {
              return new Promise((resolve, reject) => {
                const fileStream = fs.createReadStream(fileName)
                
                fileStream.on('error', (err) => reject(err));
                
                const rl = readline.createInterface({
                  input: fileStream,
                  crlfDelay: Infinity
                })
                
                rl.on('line', line => { MainUtils.inputMap[MainUtils.lineIndex++] = line })
                rl.on('close', _ => {
                    MainUtils.lineIndex = 1
                    resolve() 
                })
                rl.on('error', (err) => reject(err));
              })
          }

          static getString() {
            const ans = MainUtils.inputMap[MainUtils.lineIndex];
            MainUtils.lineIndex++;
            return ans;
          }

          static getInteger() {
            const ans = parseInt(MainUtils.inputMap[MainUtils.lineIndex]);
            MainUtils.lineIndex++;
            return ans;
          }

          static getIntegerList() {
            const size = MainUtils.getInteger();
            const list = [];
            for (let i = 0; i < size; i++) list.push(MainUtils.getInteger());
            return list;
          }
          
          static writeExpected(value) {
            const expectedPath = "/tmp/expected.txt";
            fs.writeFileSync(expectedPath, value);
          }
          
          static writeActual(value) {
            const actualPath = "/tmp/actual.txt";
            fs.writeFileSync(actualPath, value);
          }
        }
    """

    const val MAIN = """
        (async () => {
          await MainUtils.readFromFileAndSaveInMap("/tmp/testcase.txt")
          
          let codeAccepted = parseInt(process.env.CODE_ACCEPTED, 10)
          let codeWrongAnswer = parseInt(process.env.CODE_WRONG_ANSWER, 10)
          
          // Your code starts here
          
          // Your code ends here
        })()
    """

    const val IMPORTS = """
        const fs = require('node:fs');
        const path = require('node:path');
        const readline = require('node:readline')
    """
}