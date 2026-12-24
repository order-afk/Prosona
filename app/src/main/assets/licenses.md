# Prosona

Copyright © the Prosona contributors. Prosona was called Dinle up to version 1.5.3.

Source code: https://github.com/order-afk/Prosona

Prosona is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

Prosona is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details: https://www.gnu.org/licenses/gpl-3.0.html

Prosona works offline. It has no network permission, no analytics and no accounts.

# Libraries

Native code, vendored as AARs in app/libs/:

- sherpa-onnx 2.0.3 (k2-fsa): Apache License 2.0. AAR: https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-2.0.3.aar (SHA-256 4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50). Source: https://github.com/k2-fsa/sherpa-onnx/tree/v2.0.3
- ONNX Runtime 1.28.2 (Microsoft), bundled inside the sherpa-onnx AAR: MIT License. Source: https://github.com/microsoft/onnxruntime
- piper-phonemize 1.6.1 (csukuangfj fork of rhasspy/piper-phonemize): GNU GPL version 3. AAR: https://jitpack.io/com/github/csukuangfj/piper-phonemize/piper-phonemize/v1.6.1/piper-phonemize-v1.6.1.aar (SHA-256 e8cf1b31c85a199f3258144bc5c4c23b1ce942c3e5ed7fea7dd0d4227980e285). Source: https://github.com/csukuangfj/piper-phonemize/tree/v1.6.1
- espeak-ng, statically linked into piper-phonemize: GNU GPL version 3 or later. Source used by the AAR build: https://github.com/csukuangfj/espeak-ng/archive/ed530aa113046142eb5115cf2fc9157854d0ffe1.zip (commit ed530aa113046142eb5115cf2fc9157854d0ffe1)

Java and Kotlin libraries, from Maven:

- AndroidX (Core, Activity, Lifecycle, Room, DataStore), Jetpack Compose and Material 3: Apache License 2.0
- AndroidX Media3 (session, common): Apache License 2.0
- Guava (Google), used by Media3: Apache License 2.0
- Kotlin standard library and kotlinx.coroutines (JetBrains): Apache License 2.0
- jsoup (Jonathan Hedley): MIT License
- Apache Commons Compress: Apache License 2.0
- PDFBox-Android (Tom Roush, a port of Apache PDFBox), used for PDF text extraction: Apache License 2.0
- Bouncy Castle (Legion of the Bouncy Castle), cryptography used by PDFBox-Android for encrypted PDFs: MIT License (Bouncy Castle Licence)
- Material Icons (Google), a subset redrawn as Android vector drawables: Apache License 2.0

# Voices

Prosona is published in two forms. The lightweight one (the APK named arm64-v8a, and F-Droid) contains no voice. The Google Play version and the APK named with-voice also contain the three voices listed under "Built-in voices". In every version you can import more voices yourself.

Voice models are separate works, not part of Prosona's program code and not covered by its GPL license. Each voice, built in or imported, is governed by its own license, which the app shows when you import one. You are responsible for following the license of every voice you use.

## Built-in voices

These come with the Google Play version and the with-voice APK only. Prosona ships the files unchanged, as repackaged for sherpa-onnx at https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models

- Supertonic 3 (sherpa-onnx-supertonic-3-tts-int8-2026-05-11): Copyright (c) 2026 Supertone Inc. BigScience Open RAIL-M License, printed in full below. The sherpa-onnx project converted the original weights to 8-bit (int8). Original model: https://huggingface.co/Supertone/supertonic-3
- Cori, British English (vits-piper-en_GB-cori-medium): public domain. A Piper voice made by Bryce Beattie, trained from scratch on public-domain LibriVox recordings. Source: https://brycebeattie.com/files/tts/
- Norman, American English (vits-piper-en_US-norman-medium): public domain. A Piper voice made by Bryce Beattie, trained from scratch on public-domain LibriVox recordings. Source: https://brycebeattie.com/files/tts/
- espeak-ng-data, the pronunciation data both Piper voices need: GNU GPL version 3 or later. Source: https://github.com/csukuangfj/espeak-ng/tree/ed530aa113046142eb5115cf2fc9157854d0ffe1

Piper and the rhasspy/piper-voices collection, through which the two Piper voices are published, are under the MIT License.

## Quality: Supertonic 3

The Supertonic 3 weights (Supertone Inc.) are licensed under the BigScience Open RAIL-M License, whether they came with the app or you imported them. By using this voice you agree to paragraph 5 and Attachment A of that license. Its use restrictions travel with the model and apply to you:

- Do not use generated speech to impersonate a real person or to deceive anyone about who is speaking.
- Disclose that speech is machine-generated where it is shared or published.
- Use it only lawfully, and not for any use the license's Attachment A restricts.

If you pass the model on, you must include this license and pass on the same restrictions.

The Supertonic sample code is MIT-licensed, Copyright (c) 2025 Supertone Inc. The model used is the sherpa-onnx repackaging (supertonic-3-tts-int8).

## BigScience Open RAIL-M License (Supertonic 3)

BigScience Open RAIL-M License

dated August 18, 2022

Section I: PREAMBLE

This Open RAIL-M License was created by BigScience, a collaborative open innovation project aimed at the responsible development and use of large multilingual datasets and Large Language Models (“LLMs”). While a similar license was originally designed for the BLOOM model, we decided to adapt it and create this license in order to propose a general open and responsible license applicable to other machine learning based AI models (e.g. multimodal generative models).

In short, this license strives for both the open and responsible downstream use of the accompanying model. When it comes to the open character, we took inspiration from open source permissive licenses regarding the grant of IP rights. Referring to the downstream responsible use, we added use-based restrictions not permitting the use of the Model in very specific scenarios, in order for the licensor to be able to enforce the license in case potential misuses of the Model may occur. Even though downstream derivative versions of the model could be released under different licensing terms, the latter will always have to include - at minimum - the same use-based restrictions as the ones in the original license (this license).

The development and use of artificial intelligence (“AI”), does not come without concerns. The world has witnessed how AI techniques may, in some instances, become risky for the public in general. These risks come in many forms, from racial discrimination to the misuse of sensitive information.

BigScience believes in the intersection between open and responsible AI development; thus, this License aims to strike a balance between both in order to enable responsible open-science in the field of AI.

This License governs the use of the model (and its derivatives) and is informed by the model card associated with the model.

NOW THEREFORE, You and Licensor agree as follows:

1. Definitions

(a) "License" means the terms and conditions for use, reproduction, and Distribution as defined in this document.

(b) “Data” means a collection of information and/or content extracted from the dataset used with the Model, including to train, pretrain, or otherwise evaluate the Model. The Data is not licensed under this License.

(c)“Output” means the results of operating a Model as embodied in informational content resulting therefrom.

(d)“Model” means any accompanying machine-learning based assemblies (including checkpoints), consisting of learnt weights, parameters (including optimizer states), corresponding to the model architecture as embodied in the Complementary Material, that have been trained or tuned, in whole or in part on the Data, using the Complementary Material.

(e) “Derivatives of the Model” means all modifications to the Model, works based on the Model, or any other model which is created or initialized by transfer of patterns of the weights, parameters, activations or output of the Model, to the other model, in order to cause the other model to perform similarly to the Model, including - but not limited to - distillation methods entailing the use of intermediate data representations or methods based on the generation of synthetic data by the Model for training the other model.

(f)“Complementary Material” means the accompanying source code and scripts used to define, run, load, benchmark or evaluate the Model, and used to prepare data for training or evaluation, if any. This includes any accompanying documentation, tutorials, examples, etc, if any.

(g) “Distribution” means any transmission, reproduction, publication or other sharing of the Model or Derivatives of the Model to a third party, including providing the Model as a hosted service made available by electronic or other remote means - e.g. API-based or web access.

(h) “Licensor” means the copyright owner or entity authorized by the copyright owner that is granting the License, including the persons or entities that may have rights in the Model and/or distributing the Model.

(i) "You" (or "Your") means an individual or Legal Entity exercising permissions granted by this License and/or making use of the Model for whichever purpose and in any field of use, including usage of the Model in an end-use application - e.g. chatbot, translator, image generator.

(j) “Third Parties” means individuals or legal entities that are not under common control with Licensor or You.

(k) "Contribution" means any work of authorship, including the original version of the Model and any modifications or additions to that Model or Derivatives of the Model thereof, that is intentionally submitted to Licensor for inclusion in the Model by the copyright owner or by an individual or Legal Entity authorized to submit on behalf of the copyright owner. For the purposes of this definition, “submitted” means any form of electronic, verbal, or written communication sent to the Licensor or its representatives, including but not limited to communication on electronic mailing lists, source code control systems, and issue tracking systems that are managed by, or on behalf of, the Licensor for the purpose of discussing and improving the Model, but excluding communication that is conspicuously marked or otherwise designated in writing by the copyright owner as "Not a Contribution."

(l) "Contributor" means Licensor and any individual or Legal Entity on behalf of whom a Contribution has been received by Licensor and subsequently incorporated within the Model.

Section II: INTELLECTUAL PROPERTY RIGHTS

Both copyright and patent grants apply to the Model, Derivatives of the Model and Complementary Material. The Model and Derivatives of the Model are subject to additional terms as described in Section III.

2. Grant of Copyright License. Subject to the terms and conditions of this License, each Contributor hereby grants to You a perpetual, worldwide, non-exclusive, no-charge, royalty-free, irrevocable copyright license to reproduce, prepare, publicly display, publicly perform, sublicense, and distribute the Complementary Material, the Model, and Derivatives of the Model.

3. Grant of Patent License. Subject to the terms and conditions of this License and where and as applicable, each Contributor hereby grants to You a perpetual, worldwide, non-exclusive, no-charge, royalty-free, irrevocable (except as stated in this paragraph) patent license to make, have made, use, offer to sell, sell, import, and otherwise transfer the Model and the Complementary Material, where such license applies only to those patent claims licensable by such Contributor that are necessarily infringed by their Contribution(s) alone or by combination of their Contribution(s) with the Model to which such Contribution(s) was submitted. If You institute patent litigation against any entity (including a cross-claim or counterclaim in a lawsuit) alleging that the Model and/or Complementary Material or a Contribution incorporated within the Model and/or Complementary Material constitutes direct or contributory patent infringement, then any patent licenses granted to You under this License for the Model and/or Work shall terminate as of the date such litigation is asserted or filed.

Section III: CONDITIONS OF USAGE, DISTRIBUTION AND REDISTRIBUTION

4. Distribution and Redistribution. You may host for Third Party remote access purposes (e.g. software-as-a-service), reproduce and distribute copies of the Model or Derivatives of the Model thereof in any medium, with or without modifications, provided that You meet the following conditions:

a. Use-based restrictions as referenced in paragraph 5 MUST be included as an enforceable provision by You in any type of legal agreement (e.g. a license) governing the use and/or distribution of the Model or Derivatives of the Model, and You shall give notice to subsequent users You Distribute to, that the Model or Derivatives of the Model are subject to paragraph 5. This provision does not apply to the use of Complementary Material.

b. You must give any Third Party recipients of the Model or Derivatives of the Model a copy of this License;

c. You must cause any modified files to carry prominent notices stating that You changed the files;

d. You must retain all copyright, patent, trademark, and attribution notices excluding those notices that do not pertain to any part of the Model, Derivatives of the Model. You may add Your own copyright statement to Your modifications and may provide additional or different license terms and conditions - respecting paragraph 4.a. - for use, reproduction, or Distribution of Your modifications, or for any such Derivatives of the Model as a whole, provided Your use, reproduction, and Distribution of the Model otherwise complies with the conditions stated in this License.

5. Use-based restrictions. The restrictions set forth in Attachment A are considered Use-based restrictions. Therefore You cannot use the Model and the Derivatives of the Model for the specified restricted uses. You may use the Model subject to this License, including only for lawful purposes and in accordance with the License. Use may include creating any content with, finetuning, updating, running, training, evaluating and/or reparametrizing the Model. You shall require all of Your users who use the Model or a Derivative of the Model to comply with the terms of this paragraph (paragraph 5).

6. The Output You Generate. Except as set forth herein, Licensor claims no rights in the Output You generate using the Model. You are accountable for the Output you generate and its subsequent uses. No use of the output can contravene any provision as stated in the License.

Section IV: OTHER PROVISIONS

7. Updates and Runtime Restrictions. To the maximum extent permitted by law, Licensor reserves the right to restrict (remotely or otherwise) usage of the Model in violation of this License, update the Model through electronic means, or modify the Output of the Model based on updates. You shall undertake reasonable efforts to use the latest version of the Model.

8. Trademarks and related. Nothing in this License permits You to make use of Licensors’ trademarks, trade names, logos or to otherwise suggest endorsement or misrepresent the relationship between the parties; and any rights not expressly granted herein are reserved by the Licensors.

9. Disclaimer of Warranty. Unless required by applicable law or agreed to in writing, Licensor provides the Model and the Complementary Material (and each Contributor provides its Contributions) on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied, including, without limitation, any warranties or conditions of TITLE, NON-INFRINGEMENT, MERCHANTABILITY , or FITNESS FOR A PARTICULAR PURPOSE. You are solely responsible for determining the appropriateness of using or redistributing the Model, Derivatives of the Model, and the Complementary Material and assume any risks associated with Your exercise of permissions under this License.

10. Limitation of Liability. In no event and under no legal theory, whether in tort (including negligence), contract, or otherwise, unless required by applicable law (such as deliberate and grossly negligent acts) or agreed to in writing, shall any Contributor be liable to You for damages, including any direct, indirect, special, incidental, or consequential damages of any character arising as a result of this License or out of the use or inability to use the Model and the Complementary Material (including but not limited to damages for loss of goodwill, work stoppage, computer failure or malfunction, or any and all other commercial damages or losses), even if such Contributor has been advised of the possibility of such damages.

11. Accepting Warranty or Additional Liability. While redistributing the Model, Derivatives of the Model and the Complementary Material thereof, You may choose to offer, and charge a fee for, acceptance of support, warranty, indemnity, or other liability obligations and/or rights consistent with this License. However, in accepting such obligations, You may act only on Your own behalf and on Your sole responsibility, not on behalf of any other Contributor, and only if You agree to indemnify, defend, and hold each Contributor harmless for any liability incurred by, or claims asserted against, such Contributor by reason of your accepting any such warranty or additional liability.

12. If any provision of this License is held to be invalid, illegal or unenforceable, the remaining provisions shall be unaffected thereby and remain valid as if such provision had not been set forth herein.

END OF TERMS AND CONDITIONS

Attachment A

Use Restrictions

You agree not to use the Model or Derivatives of the Model:

(a) In any way that violates any applicable national, federal, state, local or international law or regulation;

(b) For the purpose of exploiting, harming or attempting to exploit or harm minors in any way;

(c) To generate or disseminate verifiably false information and/or content with the purpose of harming others;

(d) To generate or disseminate personal identifiable information that can be used to harm an individual;

(e) To generate or disseminate information and/or content (e.g. images, code, posts, articles), and place the information and/or content in any context (e.g. bot generating tweets) without expressly and intelligibly disclaiming that the information and/or content is machine generated;

(f) To defame, disparage or otherwise harass others;

(g) To impersonate or attempt to impersonate (e.g. deepfakes) others without their consent;

(h) For fully automated decision making that adversely impacts an individual’s legal rights or otherwise creates or modifies a binding, enforceable obligation;

(i) For any use intended to or which has the effect of discriminating against or harming individuals or groups based on online or offline social behavior or known or predicted personal or personality characteristics;

(j) To exploit any of the vulnerabilities of a specific group of persons based on their age, social, physical or mental characteristics, in order to materially distort the behavior of a person pertaining to that group in a manner that causes or is likely to cause that person or another person physical or psychological harm;

(k) For any use intended to or which has the effect of discriminating against individuals or groups based on legally protected characteristics or categories;

(l) To provide medical advice and medical results interpretation;

(m) To generate or disseminate information for the purpose to be used for administration of justice, law enforcement, immigration or asylum processes, such as predicting an individual will commit fraud/crime commitment (e.g. by text profiling, drawing causal relationships between assertions made in documents, indiscriminate and arbitrarily-targeted use).

## Eco: Piper voices

Each Piper voice is trained on its own dataset, and the dataset's license applies to that voice. A voice that was fine-tuned from another one carries that one's terms too. Read the voice's MODEL_CARD before you use or share its output.

- tr_TR-fettah-medium: dataset CC0 1.0 (public domain). The default Turkish Eco voice.
- tr_TR-dfki-medium: dataset CC BY-NC-SA 4.0, non-commercial use only.
- en_GB-cori-medium and en_US-norman-medium: public domain, trained from scratch. Built in where the app comes with voices.
- Other voices, English ones included: see the MODEL_CARD inside the voice package.

# Fonts

## Literata 3.103

Copyright 2017 The Literata Project Authors (https://github.com/googlefonts/literata)

This Font Software is licensed under the SIL Open Font License, Version 1.1. The license is copied below, and is also available with a FAQ at: http://scripts.sil.org/OFL

Prosona bundles a Modified Version of the Literata static fonts (Regular, Italic, SemiBold, SemiBold Italic) from Google Fonts, taken from the npm package @expo-google-fonts/literata 0.4.3. The changes: the fonts are subset with scripts/subset_fonts.py to Latin (Turkish, Romanian and Vietnamese included), modern Cyrillic and common punctuation, hinting is removed, and the non-breaking hyphen (U+2011) and narrow no-break space (U+202F) are mapped to the font's existing hyphen and thin-space glyphs. Literata has no Reserved Font Name.

SIL OPEN FONT LICENSE Version 1.1 - 26 February 2007

PREAMBLE

The goals of the Open Font License (OFL) are to stimulate worldwide development of collaborative font projects, to support the font creation efforts of academic and linguistic communities, and to provide a free and open framework in which fonts may be shared and improved in partnership with others.

The OFL allows the licensed fonts to be used, studied, modified and redistributed freely as long as they are not sold by themselves. The fonts, including any derivative works, can be bundled, embedded, redistributed and/or sold with any software provided that any reserved names are not used by derivative works. The fonts and derivatives, however, cannot be released under any other type of license. The requirement for fonts to remain under this license does not apply to any document created using the fonts or their derivatives.

DEFINITIONS

"Font Software" refers to the set of files released by the Copyright Holder(s) under this license and clearly marked as such. This may include source files, build scripts and documentation.

"Reserved Font Name" refers to any names specified as such after the copyright statement(s).

"Original Version" refers to the collection of Font Software components as distributed by the Copyright Holder(s).

"Modified Version" refers to any derivative made by adding to, deleting, or substituting -- in part or in whole -- any of the components of the Original Version, by changing formats or by porting the Font Software to a new environment.

"Author" refers to any designer, engineer, programmer, technical writer or other person who contributed to the Font Software.

PERMISSION & CONDITIONS

Permission is hereby granted, free of charge, to any person obtaining a copy of the Font Software, to use, study, copy, merge, embed, modify, redistribute, and sell modified and unmodified copies of the Font Software, subject to the following conditions:

1) Neither the Font Software nor any of its individual components, in Original or Modified Versions, may be sold by itself.

2) Original or Modified Versions of the Font Software may be bundled, redistributed and/or sold with any software, provided that each copy contains the above copyright notice and this license. These can be included either as stand-alone text files, human-readable headers or in the appropriate machine-readable metadata fields within text or binary files as long as those fields can be easily viewed by the user.

3) No Modified Version of the Font Software may use the Reserved Font Name(s) unless explicit written permission is granted by the corresponding Copyright Holder. This restriction only applies to the primary font name as presented to the users.

4) The name(s) of the Copyright Holder(s) or the Author(s) of the Font Software shall not be used to promote, endorse or advertise any Modified Version, except to acknowledge the contribution(s) of the Copyright Holder(s) and the Author(s) or with their explicit written permission.

5) The Font Software, modified or unmodified, in part or in whole, must be distributed entirely under this license, and must not be distributed under any other license. The requirement for fonts to remain under this license does not apply to any document created using the Font Software.

TERMINATION

This license becomes null and void if any of the above conditions are not met.

DISCLAIMER

THE FONT SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO ANY WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT OF COPYRIGHT, PATENT, TRADEMARK, OR OTHER RIGHT. IN NO EVENT SHALL THE COPYRIGHT HOLDER BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, INCLUDING ANY GENERAL, SPECIAL, INDIRECT, INCIDENTAL, OR CONSEQUENTIAL DAMAGES, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF THE USE OR INABILITY TO USE THE FONT SOFTWARE OR FROM OTHER DEALINGS IN THE FONT SOFTWARE.

## Fonts added in version 1.4

The reader offers thirteen more font families. Each bundled one is licensed under the SIL Open Font License, Version 1.1; the full text is copied once, under Literata above, and is also available with a FAQ at: http://scripts.sil.org/OFL

A font with a Reserved Font Name is bundled byte for byte as released upstream, because the license does not allow a Modified Version to use that name. A font without one is bundled as a Modified Version: where the source is a variable font, static Regular (400) and Bold (700) instances are made with fontTools, then every file is subset with scripts/subset_fonts.py to Basic Latin, Latin-1, Latin Extended-A, Romanian Ș ș Ț ț, general punctuation, currency signs, ™ and −, keeping the kern, liga, clig, calt, locl, mark and mkmk layout features and dropping the DSIG table.

## Merriweather 2.200

Copyright 2020 The Merriweather Project Authors (https://github.com/EbenSorkin/Merriweather4) with Reserved Font Name "Merriweather".

License: SIL Open Font License 1.1.

Bundled unmodified from github.com/SorkinType/Merriweather, fonts/ttf/ (Regular, Italic, Bold, Bold Italic).

## Source Serif 4, version 4.004

Copyright 2014 The Source Serif 4 Project Authors (https://github.com/adobe-fonts/source-serif)

License: SIL Open Font License 1.1. No Reserved Font Name.

Modified Version: Regular, Italic, Bold and Bold Italic, instanced at opsz 20 from the Google Fonts variable fonts (ofl/sourceserif4), then subset as described above.

## Lora 3.008

Copyright 2011 The Lora Project Authors (https://github.com/cyrealtype/Lora-Cyrillic), with Reserved Font Name "Lora".

License: SIL Open Font License 1.1.

Bundled unmodified from Google Fonts (ofl/lora): the upright and italic variable fonts. Weights are picked at runtime on the font's wght axis; the files are not changed.

## Roboto

Roboto is the Android system font. Prosona uses the copy on the phone and bundles nothing.

## Source Sans 3, version 3.052

Copyright 2010-2020 Adobe (http://www.adobe.com/), with Reserved Font Name 'Source'. All Rights Reserved. Source is a trademark of Adobe in the United States and/or other countries.

License: SIL Open Font License 1.1.

Bundled unmodified from Google Fonts (ofl/sourcesans3): the upright and italic variable fonts.

## PT Sans 2.003

Copyright (c) 2010, ParaType Ltd. (http://www.paratype.com/public), with Reserved Font Names "PT Sans" and "ParaType".

License: SIL Open Font License 1.1.

Bundled unmodified from Google Fonts (ofl/ptsans): the ParaType web build, Regular, Italic, Bold and Bold Italic.

## Noto Sans 2.015

Copyright 2022 The Noto Project Authors (https://github.com/notofonts/latin-greek-cyrillic)

License: SIL Open Font License 1.1. No Reserved Font Name.

Modified Version: Regular, Italic, Bold and Bold Italic, instanced at wdth 100 from the Google Fonts variable fonts (ofl/notosans), then subset as described above.

## Atkinson Hyperlegible Next 2.001

Copyright 2020-2024 The Atkinson Hyperlegible Next Project Authors (https://github.com/googlefonts/atkinson-hyperlegible-next)

License: SIL Open Font License 1.1. No Reserved Font Name.

Modified Version: Regular, Italic, Bold and Bold Italic, instanced from the Google Fonts variable fonts (ofl/atkinsonhyperlegiblenext), then subset as described above. Prosona ships Next rather than the original Atkinson Hyperlegible, which has no İ.

## OpenDyslexic 0.990

Copyright (c) 2019-07-29, Abbie Gonzalez (https://abbiecod.es|support@abbiecod.es), with Reserved Font Name OpenDyslexic.

Copyright (c) 12/2012 - 2019

License: SIL Open Font License 1.1.

Bundled unmodified from github.com/antijingoist/opendyslexic, compiled/ (Regular, Italic, Bold and Bold Italic OTF).

## Roboto Mono 3.001

Copyright 2015 The Roboto Mono Project Authors (https://github.com/googlefonts/robotomono)

License: SIL Open Font License 1.1. No Reserved Font Name.

Modified Version: Regular, Italic, Bold and Bold Italic, instanced from the Google Fonts variable fonts (ofl/robotomono), then subset as described above.

## Source Code Pro 1.026

Copyright 2010, 2012 Adobe Systems Incorporated (http://www.adobe.com/), with Reserved Font Name 'Source'. All Rights Reserved. Source is a trademark of Adobe Systems Incorporated in the United States and/or other countries.

License: SIL Open Font License 1.1.

Bundled unmodified from Google Fonts (ofl/sourcecodepro): the upright and italic variable fonts.

## Alice 2.003

Copyright 2011 The Alice Project Authors (https://github.com/cyrealtype/Alice)

License: SIL Open Font License 1.1. No Reserved Font Name.

Modified Version: the static Regular from Google Fonts (ofl/alice), subset as described above. Alice has no Ğ, ğ, İ, Ş or ş; Android draws those letters from a fallback font.

## Comfortaa 3.105

Copyright 2011 The Comfortaa Project Authors (https://github.com/alexeiva/comfortaa), with Reserved Font Name "Comfortaa".

License: SIL Open Font License 1.1.

Bundled unmodified from Google Fonts (ofl/comfortaa): the variable font (wght 300 to 700). It has no italic; Android slants the upright for italic text.
