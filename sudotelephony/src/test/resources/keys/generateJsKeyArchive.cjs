/*
 * Copyright © 2026 Anonyome Labs, Inc. All rights reserved.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

/*
 * Generates the JS key archive fixture used by SymmetricKeyCrossPlatformTest.
 *
 * Usage, with the Sudo Telephony JS SDK checked out at tag 4.0.0 and built
 * (`yarn install && yarn build:transpile`):
 *
 *   node generateJsKeyArchive.cjs /path/to/sudo-telephony-js js-4.0.0-key-archive.json
 *
 * It creates the user's symmetric key the way the JS SDK does on the first
 * blockPhoneNumbers call, in a key store under the default namespace
 * (DEFAULT_KEY_NAMESPACE, `sudo-telephony`), seals a phone number with the JS
 * blocked phone number sealer, and exports the key archive with exportKeys.
 * The archive holds the symmetric key and its `telephony-symmetric-key-id`
 * password entry. Each run produces a new key, so a new fixture.
 */
const fs = require('fs')
const { createRequire } = require('module')
const path = require('path')

const [jsRepo, outputFile] = process.argv.slice(2).map((arg) => path.resolve(arg))
const jsRequire = createRequire(path.join(jsRepo, 'package.json'))
const { DefaultSudoKeyManager } = jsRequire('@sudoplatform/sudo-common')
const { WebSudoCryptoProvider } = jsRequire(
  '@sudoplatform/sudo-web-crypto-provider',
)
const { DEFAULT_KEY_NAMESPACE } = jsRequire('./cjs/public/sudoTelephonyClient')
const { DefaultDeviceKeyWorker, SYMMETRIC_KEY_ID } = jsRequire(
  './cjs/private/data/common/deviceKeyWorker',
)
const { DefaultBlockedPhoneNumberSealer } = jsRequire(
  './cjs/private/data/blocked-phone-number/defaultBlockedPhoneNumberSealer',
)

const PHONE_NUMBER = '+14155550123'

async function main() {
  const keyManager = new DefaultSudoKeyManager(
    new WebSudoCryptoProvider(
      DEFAULT_KEY_NAMESPACE,
      'com.sudoplatform.appservicename',
    ),
  )
  const deviceKeyWorker = new DefaultDeviceKeyWorker(keyManager)
  const [sealed] = await new DefaultBlockedPhoneNumberSealer(
    deviceKeyWorker,
  ).seal([PHONE_NUMBER])
  const archive = await deviceKeyWorker.exportKeys()
  const recordedKeyId = new TextDecoder().decode(
    await keyManager.getPassword(SYMMETRIC_KEY_ID),
  )
  if (recordedKeyId !== sealed.keyId) {
    throw new Error(`${SYMMETRIC_KEY_ID} is ${recordedKeyId}, not ${sealed.keyId}`)
  }
  fs.writeFileSync(
    outputFile,
    JSON.stringify(
      {
        namespace: DEFAULT_KEY_NAMESPACE,
        keyId: sealed.keyId,
        plainText: PHONE_NUMBER,
        algorithm: sealed.algorithm,
        sealed: sealed.base64EncodedSealedData,
        archive: Buffer.from(archive).toString('base64'),
      },
      null,
      2,
    ) + '\n',
  )
}

main().catch((err) => {
  console.error(err)
  process.exit(1)
})
