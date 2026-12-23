package dev.patchbay.core.home

// Generated from GeoNames (https://www.geonames.org, CC BY 4.0) through geonamescache 3.0.2: the 1,500 largest cities, every capital and the
// eight largest places of each country. Largest first. name|plain-letters search name if different|country|latitude|longitude. Rounded to 0.01 degrees (about 1 km).

internal const val COUNTRY_NAMES: String = "AD=Andorra|AE=United Arab Emirates|AF=Afghanistan|AG=Antigua and Barbuda|AI=Anguilla|AL=Albania|AM=Armenia|AO=Angola|AR=Argentina|AS=American Samoa|AT=Austria|AU=Australia|AW=Aruba|AX=Aland Islands|AZ=Azerbaijan|BA=Bosnia and Herzegovina|BB=Barbados|BD=Bangladesh|BE=Belgium|BF=Burkina Faso|BG=Bulgaria|BH=Bahrain|BI=Burundi|BJ=Benin|BL=Saint Barthelemy|BM=Bermuda|BN=Brunei|BO=Bolivia|BQ=Bonaire, Saint Eustatius and Saba |BR=Brazil|BS=Bahamas|BT=Bhutan|BW=Botswana|BY=Belarus|BZ=Belize|CA=Canada|CC=Cocos Islands|CD=Democratic Republic of the Congo|CF=Central African Republic|CG=Republic of the Congo|CH=Switzerland|CI=Ivory Coast|CK=Cook Islands|CL=Chile|CM=Cameroon|CN=China|CO=Colombia|CR=Costa Rica|CU=Cuba|CV=Cabo Verde|CW=Curacao|CX=Christmas Island|CY=Cyprus|CZ=Czechia|DE=Germany|DJ=Djibouti|DK=Denmark|DM=Dominica|DO=Dominican Republic|DZ=Algeria|EC=Ecuador|EE=Estonia|EG=Egypt|EH=Western Sahara|ER=Eritrea|ES=Spain|ET=Ethiopia|FI=Finland|FJ=Fiji|FK=Falkland Islands|FM=Micronesia|FO=Faroe Islands|FR=France|GA=Gabon|GB=United Kingdom|GD=Grenada|GE=Georgia|GF=French Guiana|GG=Guernsey|GH=Ghana|GI=Gibraltar|GL=Greenland|GM=Gambia|GN=Guinea|GP=Guadeloupe|GQ=Equatorial Guinea|GR=Greece|GS=South Georgia and the South Sandwich Islands|GT=Guatemala|GU=Guam|GW=Guinea-Bissau|GY=Guyana|HK=Hong Kong|HN=Honduras|HR=Croatia|HT=Haiti|HU=Hungary|ID=Indonesia|IE=Ireland|IL=Israel|IM=Isle of Man|IN=India|IQ=Iraq|IR=Iran|IS=Iceland|IT=Italy|JE=Jersey|JM=Jamaica|JO=Jordan|JP=Japan|KE=Kenya|KG=Kyrgyzstan|KH=Cambodia|KI=Kiribati|KM=Comoros|KN=Saint Kitts and Nevis|KP=North Korea|KR=South Korea|KW=Kuwait|KY=Cayman Islands|KZ=Kazakhstan|LA=Laos|LB=Lebanon|LC=Saint Lucia|LI=Liechtenstein|LK=Sri Lanka|LR=Liberia|LS=Lesotho|LT=Lithuania|LU=Luxembourg|LV=Latvia|LY=Libya|MA=Morocco|MC=Monaco|MD=Moldova|ME=Montenegro|MF=Saint Martin|MG=Madagascar|MH=Marshall Islands|MK=North Macedonia|ML=Mali|MM=Myanmar|MN=Mongolia|MO=Macao|MP=Northern Mariana Islands|MQ=Martinique|MR=Mauritania|MS=Montserrat|MT=Malta|MU=Mauritius|MV=Maldives|MW=Malawi|MX=Mexico|MY=Malaysia|MZ=Mozambique|NA=Namibia|NC=New Caledonia|NE=Niger|NF=Norfolk Island|NG=Nigeria|NI=Nicaragua|NL=The Netherlands|NO=Norway|NP=Nepal|NR=Nauru|NU=Niue|NZ=New Zealand|OM=Oman|PA=Panama|PE=Peru|PF=French Polynesia|PG=Papua New Guinea|PH=Philippines|PK=Pakistan|PL=Poland|PM=Saint Pierre and Miquelon|PN=Pitcairn|PR=Puerto Rico|PS=Palestinian Territory|PT=Portugal|PW=Palau|PY=Paraguay|QA=Qatar|RE=Reunion|RO=Romania|RS=Serbia|RU=Russia|RW=Rwanda|SA=Saudi Arabia|SB=Solomon Islands|SC=Seychelles|SD=Sudan|SE=Sweden|SG=Singapore|SH=Saint Helena|SI=Slovenia|SJ=Svalbard and Jan Mayen|SK=Slovakia|SL=Sierra Leone|SM=San Marino|SN=Senegal|SO=Somalia|SR=Suriname|SS=South Sudan|ST=Sao Tome and Principe|SV=El Salvador|SX=Sint Maarten|SY=Syria|SZ=Eswatini|TC=Turks and Caicos Islands|TD=Chad|TF=French Southern Territories|TG=Togo|TH=Thailand|TJ=Tajikistan|TL=Timor Leste|TM=Turkmenistan|TN=Tunisia|TO=Tonga|TR=Turkey|TT=Trinidad and Tobago|TV=Tuvalu|TW=Taiwan|TZ=Tanzania|UA=Ukraine|UG=Uganda|US=United States|UY=Uruguay|UZ=Uzbekistan|VA=Vatican|VC=Saint Vincent and the Grenadines|VE=Venezuela|VG=British Virgin Islands|VI=U.S. Virgin Islands|VN=Vietnam|VU=Vanuatu|WF=Wallis and Futuna|WS=Samoa|XK=Kosovo|YE=Yemen|YT=Mayotte|ZA=South Africa|ZM=Zambia|ZW=Zimbabwe"

private const val CITIES_1: String = """
Shanghai||CN|31.22|121.46
Beijing||CN|39.91|116.40
Shenzhen||CN|22.55|114.07
Guangzhou||CN|23.12|113.25
Kinshasa||CD|-4.33|15.31
Istanbul||TR|41.01|28.95
Lagos||NG|6.45|3.39
Ho Chi Minh City||VN|10.82|106.63
Chengdu||CN|30.67|104.07
Lahore||PK|31.56|74.35
Mumbai||IN|19.07|72.88
São Paulo|sao paulo|BR|-23.55|-46.64
Mexico City||MX|19.43|-99.13
Karachi||PK|24.86|67.01
Tianjin||CN|39.14|117.18
Delhi||IN|28.65|77.23
Wuhan||CN|30.58|114.27
Moscow||RU|55.75|37.62
Dhaka||BD|23.71|90.41
Seoul||KR|37.57|126.98
Tokyo||JP|35.69|139.69
Dongguan||CN|23.02|113.75
Cairo||EG|30.06|31.25
Xi’an|xian|CN|34.26|108.93
Johannesburg||ZA|-26.20|28.04
Nanjing||CN|32.06|118.78
Hangzhou||CN|30.29|120.16
Foshan||CN|23.03|113.13
London||GB|51.51|-0.13
New York City||US|40.71|-74.01
Jakarta||ID|-6.21|106.85
Bengaluru||IN|12.97|77.59
Hanoi||VN|21.02|105.84
Taipei||TW|25.05|121.53
Lima||PE|-12.04|-77.03
Bogotá|bogota|CO|4.61|-74.08
Chongqing||CN|29.56|106.56
Hong Kong||HK|22.28|114.17
Baghdad||IQ|33.34|44.40
Wuzhong||CN|37.99|106.20
Qingdao||CN|36.06|120.38
Tehran||IR|35.69|51.42
Shenyang||CN|41.79|123.43
Hyderabad||IN|17.38|78.46
Rio de Janeiro||BR|-22.91|-43.18
Suzhou||CN|31.30|120.60
Puxi||CN|31.24|121.47
Ahmedabad||IN|23.03|72.59
Abidjan||CI|5.35|-4.00
Pudong||CN|31.24|121.50
Sydney||AU|-33.87|151.21
Singapore||SG|1.29|103.85
Melbourne||AU|-37.81|144.96
Dar es Salaam||TZ|-6.82|39.27
Saint Petersburg||RU|59.94|30.31
Alexandria||EG|31.20|29.92
Harbin||CN|45.75|126.65
Bangkok||TH|13.75|100.50
Hefei||CN|31.86|117.28
Dalian||CN|38.91|121.60
Kano||NG|12.00|8.52
Santiago||CL|-33.46|-70.65
Cape Town||ZA|-33.93|18.42
Peshawar||PK|34.01|71.58
Changchun||CN|43.88|125.32
Jeddah||SA|21.49|39.19
Chennai||IN|13.09|80.28
Kolkata||IN|22.56|88.36
Xiamen||CN|24.48|118.08
Surat||IN|21.20|72.83
Yangon||MM|16.81|96.16
Bao'an|baoan|CN|22.55|113.88
Kabul||AF|34.53|69.17
Nairobi||KE|-1.28|36.82
Wuxi||CN|31.57|120.29
Giza||EG|30.01|31.21
Jinan||CN|36.67|117.00
Taiyuan||CN|37.87|112.56
Zhengzhou||CN|34.76|113.65
Bamako||ML|12.61|-7.98
Riyadh||SA|24.69|46.72
New Taipei City||TW|25.06|121.46
New Territories||HK|22.42|114.11
Shijiazhuang||CN|38.04|114.48
Chattogram||BD|22.34|91.83
Addis Ababa||ET|9.02|38.75
Kunming||CN|25.04|102.72
Zhongshan||CN|22.52|113.38
Nanning||CN|22.82|108.32
Shantou||CN|23.35|116.68
Los Angeles||US|34.05|-118.24
Faisalabad||PK|31.42|73.09
Dubai||AE|25.08|55.31
Yokohama||JP|35.43|139.65
Fuzhou||CN|26.06|119.31
Ningbo||CN|29.88|121.55
Casablanca||MA|33.59|-7.61
Ibadan||NG|7.38|3.91
Puyang||CN|29.46|119.89
Ankara||TR|39.92|32.85
Shiyan||CN|32.65|110.78
Berlin||DE|52.52|13.41
Tangshan||CN|39.64|118.18
Rawalpindi||PK|33.60|73.05
Lüliang|luliang|CN|37.52|111.14
Durban||ZA|-29.86|31.03
Changzhou||CN|31.77|119.95
Busan||KR|35.10|129.03
Madrid||ES|40.42|-3.70
Pyongyang||KP|39.03|125.75
Zibo||CN|36.79|118.06
Pune||IN|18.52|73.86
Bursa||TR|40.20|29.06
Changsha||CN|28.20|112.97
Quezon City||PH|14.65|121.05
Jaipur||IN|26.92|75.79
Guiyang||CN|26.58|106.72
Ürümqi|urumqi|CN|43.80|87.60
Surabaya||ID|-7.25|112.75
Incheon||KR|37.46|126.71
Lanzhou||CN|36.06|103.84
Caracas||VE|10.49|-66.88
Kyiv||UA|50.45|30.52
İzmir|izmir|TR|38.41|27.14
Huizhou||CN|23.11|114.42
Buenos Aires||AR|-34.61|-58.38
Haikou||CN|20.03|110.35
Taichung||TW|24.15|120.68
Kanpur||IN|26.47|80.35
Toronto||CA|43.71|-79.40
Quito||EC|-0.23|-78.52
Brisbane||AU|-27.47|153.03
Luanda||AO|-8.84|13.23
Osaka||JP|34.69|135.50
Linyi||CN|35.06|118.34
Baoding||CN|38.87|115.46
Kaohsiung||TW|22.62|120.31
Brooklyn||US|40.65|-73.95
Guayaquil||EC|-2.20|-79.89
Belo Horizonte||BR|-19.92|-43.94
Minhang||CN|31.11|121.37
Bazhong||CN|31.87|106.74
Salvador||BR|-12.98|-38.49
Abuja||NG|9.06|7.50
Gazipur||BD|24.00|90.42
Chicago||US|41.85|-87.65
Wenzhou||CN|28.00|120.67
Bekasi||ID|-6.23|106.99
Dakar||SN|14.69|-17.44
Haiphong||VN|20.86|106.68
Yunfu||CN|22.93|112.04
Navi Mumbai||IN|19.04|73.02
Mogadishu||SO|2.04|45.34
Kumasi||GH|6.69|-1.62
Bandung||ID|-6.92|107.61
Gujranwala||PK|32.16|74.19
Huai'an|huaian|CN|33.59|119.02
Medan||ID|3.58|98.67
Lucknow||IN|26.84|80.92
Ouagadougou||BF|12.37|-1.53
Nagpur||IN|21.15|79.08
Fortaleza||BR|-3.72|-38.54
Cali||CO|3.43|-76.52
Perth||AU|-31.95|115.86
Daegu||KR|35.87|128.59
Algiers||DZ|36.73|3.09
Nanchang||CN|28.68|115.85
Baku||AZ|40.38|49.89
Hohhot||CN|40.81|111.65
Nagoya||JP|35.18|136.91
Rome||IT|41.89|12.51
Queens||US|40.68|-73.84
Houston||US|29.76|-95.36
Mashhad||IR|36.30|59.61
Shaoxing||CN|30.00|120.58
Nantong||CN|32.03|120.87
Baoshan||CN|31.41|121.49
Kowloon||HK|22.32|114.18
Yantai||CN|37.48|121.44
Gaziantep||TR|37.06|37.38
Lubumbashi||CD|-11.66|27.48
Manaus||BR|-3.10|-60.02
Lusaka||ZM|-15.41|28.29
Brasília|brasilia|BR|-15.78|-47.93
Zhuhai||CN|22.28|113.57
Santo Domingo||DO|18.47|-69.89
Lomé|lome|TG|6.13|1.22
Multan||PK|30.20|71.48
Havana||CU|23.13|-82.38
Depok||ID|-6.40|106.82
Baotou||CN|40.65|109.84
Paris||FR|48.85|2.35
Coimbatore||IN|11.01|76.97
Qingyang||CN|35.71|107.64
Port Harcourt||NG|4.78|7.01
Pretoria||ZA|-25.74|28.19
Córdoba|cordoba|AR|-31.41|-64.19
Mbuji-Mayi||CD|-6.14|23.59
Aleppo||SY|36.20|37.16
Kunshan||CN|31.38|120.95
Al Mawşil al Jadīdah|al mawsil al jadidah|IQ|36.33|43.11
Weifang||CN|36.71|119.10
Zunyi||CN|27.69|106.91
Al Başrah al Qadīmah|al basrah al qadimah|IQ|30.50|47.82
La Paz||BO|-16.50|-68.15
Lianyungang||CN|34.60|119.22
Medellín|medellin|CO|6.25|-75.57
Indore||IN|22.72|75.83
Brazzaville||CG|-4.27|15.28
Tashkent||UZ|41.26|69.22
Ganzhou||CN|25.85|114.93
Almaty||KZ|43.25|76.91
Khartoum||SD|15.55|32.53
Hamburg||DE|53.55|9.99
Sapporo||JP|43.07|141.35
Songjiang||CN|31.03|121.22
Accra||GH|5.56|-0.20
Curitiba||BR|-25.43|-49.27
Ordos||CN|39.61|109.78
Sanaa||YE|15.35|44.21
Conakry||GN|9.54|-13.68
Tangerang||ID|-6.18|106.63
Tijuana||MX|32.50|-117.00
Hyderabad||PK|25.40|68.38
Beirut||LB|33.89|35.50
Jieyang||CN|23.54|116.37
Jilin||CN|43.85|126.56
Jiading||CN|31.39|121.24
Bucharest||RO|44.43|26.11
Camayenne||GN|9.54|-13.69
Kakamega||KE|0.28|34.75
Shangqiu||CN|34.41|115.66
Nanchong||CN|30.80|106.08
Tainan||TW|22.99|120.21
Datong||CN|40.09|113.29
Kaduna||NG|10.53|7.44
Omdurman||SD|15.64|32.48
Davao||PH|7.07|125.61
Thāne|thane|IN|19.20|72.96
Iztapalapa||MX|19.36|-99.06
Diyarbakır|diyarbakir|TR|37.91|40.22
Santa Cruz de la Sierra||BO|-17.79|-63.18
Vadodara||IN|22.30|73.21
Adana||TR|36.99|35.33
Nanyang||CN|33.01|112.55
Abu Dhabi||AE|24.45|54.40
Palembang||ID|-2.92|104.75
Sharjah||AE|25.33|55.41
Bhopal||IN|23.25|77.40
Jiangmen||CN|22.58|113.08
Benin City||NG|6.34|5.63
Jiangyin||CN|31.91|120.26
Fuyang||CN|32.90|115.82
Montréal|montreal|CA|45.51|-73.59
Bayan Nur||CN|40.74|107.39
Maracaibo||VE|10.64|-71.61
Chaozhou||CN|23.65|116.62
Minsk||BY|53.90|27.57
Budapest||HU|47.50|19.04
Qingyuan||CN|23.70|113.03
Tai’an|taian|CN|36.19|117.12
Rasapūdipalem|rasapudipalem|IN|17.73|83.32
Pimpri-Chinchwad||IN|18.62|73.80
Caloocan||PH|14.65|120.97
Warsaw||PL|52.23|21.01
Soweto||ZA|-26.27|27.86
Semarang||ID|-6.99|110.42
Puebla||MX|19.05|-98.21
Vienna||AT|48.21|16.37
Barcelona||ES|41.39|2.16
Patna||IN|25.59|85.14
Mosul||IQ|36.34|43.12
Kallakurichi||IN|11.73|78.96
Kampala||UG|0.32|32.58
Xining||CN|36.63|101.76
Changshu||CN|31.65|120.74
Huainan||CN|32.63|117.00
Rabat||MA|34.01|-6.83
Recife||BR|-8.05|-34.88
Phoenix||US|33.45|-112.07
Suzhou||CN|33.64|116.98
Ecatepec de Morelos||MX|19.60|-99.06
Lu’an|luan|CN|31.74|116.52
Valencia||VE|10.16|-68.00
Ludhiana||IN|30.91|75.85
Yancheng||CN|33.36|120.16
Novosibirsk||RU|55.02|82.93
Erbil||IQ|36.19|44.01
Fukuoka||JP|33.60|130.42
Taizhou||CN|32.49|119.91
Daqing||CN|46.58|125.00
Manila||PH|14.60|120.98
Wuhu||CN|31.35|118.43
Santiago de Querétaro|santiago de queretaro|MX|20.59|-100.39
Dazhou||CN|31.21|107.46
Yangzhou||CN|32.40|119.44
León de los Aldama|leon de los aldama|MX|21.12|-101.68
Makkah||SA|21.43|39.83
Philadelphia||US|39.95|-75.16
Phnom Penh||KH|11.56|104.92
Guilin||CN|25.28|110.30
Damascus||SY|33.51|36.29
Quetta||PK|30.18|67.00
Zhaoqing||CN|23.05|112.46
Onitsha||NG|6.15|6.79
Mianyang||CN|31.47|104.68
Auckland||NZ|-36.85|174.76
Isfahan||IR|32.65|51.67
Wanzhou||CN|30.76|108.40
Astana||KZ|51.18|71.45
Harare||ZW|-17.83|31.05
Monrovia||LR|6.30|-10.80
Putian||CN|25.44|119.01
Kawasaki||JP|35.52|139.72
Goiânia|goiania|BR|-16.68|-49.25
San Antonio||US|29.42|-98.49
Kobe||JP|34.69|135.18
Stockholm||SE|59.33|18.07
Ciudad Juárez|ciudad juarez|MX|31.72|-106.46
Cần Thơ|can tho|VN|10.04|105.79
Munich||DE|48.14|11.58
Khulna||BD|22.81|89.56
Belém|belem|BR|-1.46|-48.50
Yekaterinburg||RU|56.86|60.62
Porto Alegre||BR|-30.03|-51.23
Yinchuan||CN|38.47|106.27
Manhattan||US|40.78|-73.97
Nashik||IN|20.00|73.79
Taizhou||CN|28.66|121.43
Asunción|asuncion|PY|-25.29|-57.65
Yiwu||CN|29.32|120.08
Zapopan||MX|20.72|-103.39
Makassar||ID|-5.15|119.43
Adelaide||AU|-34.93|138.60
Quanzhou||CN|24.91|118.59
Madurai||IN|9.92|78.12
Jinhua||CN|29.11|119.64
Kyoto||JP|35.02|135.75
Cixi||CN|30.18|121.25
Changde||CN|29.03|111.70
Kuala Lumpur||MY|3.14|101.69
Kayseri||TR|38.73|35.49
Kaifeng||CN|34.80|114.31
Anshan||CN|41.12|122.99
Karaj||IR|35.83|50.99
Kathmandu||NP|27.70|85.32
Daejeon||KR|36.35|127.38
Baoji||CN|34.37|107.24
Suqian||CN|33.95|118.30
Liuzhou||CN|24.32|109.41
Tirunelveli||IN|8.73|77.68
Konya||TR|37.87|32.48
Zhangjiagang||CN|31.86|120.54
Agra||IN|27.18|78.02
South Tangerang||ID|-6.29|106.72
Tabriz||IR|38.08|46.29
Kharkiv||UA|49.98|36.25
Jinjiang||CN|24.82|118.57
Faridabad||IN|28.41|77.31
Bozhou||CN|33.88|115.77
Qujing||CN|25.48|103.78
San Diego||US|32.72|-117.16
Gwangju||KR|35.15|126.92
Zhanjiang||CN|21.23|110.39
Fushun||CN|41.89|123.94
Rājkot|rajkot|IN|22.29|70.79
Luoyang||CN|34.67|112.44
Guadalajara||MX|20.68|-103.35
The Bronx||US|40.85|-73.87
Guankou||CN|28.16|113.63
Huế|hue|VN|16.46|107.60
Milan||IT|45.46|9.19
Najafgarh||IN|28.61|76.98
N'Djamena|ndjamena|TD|12.11|15.04
Handan||CN|36.61|114.49
Bannu||PK|32.99|70.60
Yichang||CN|30.71|111.28
Antananarivo||MG|-18.91|47.54
Heze||CN|35.24|115.47
Abobo||CI|5.42|-4.02
Jamshedpur||IN|22.80|86.19
Douala||CM|4.05|9.70
Antalya||TR|36.91|30.70
Basrah||IQ|30.51|47.78
Dallas||US|32.78|-96.81
Saitama||JP|35.91|139.66
Gorakhpur||IN|29.45|75.67
Niamey||NE|13.51|2.11
Liupanshui||CN|26.59|104.83
Taguig||PH|14.52|121.08
Maoming||CN|21.67|110.91
Calgary||CA|51.05|-114.09
Tripoli||LY|32.89|13.19
Madinah||SA|24.47|39.61
Yaoundé|yaounde|CM|3.87|11.52
Batam||ID|1.15|104.02
Qinzhou||CN|21.98|108.65
Luohe||CN|33.57|114.03
Xiangyang||CN|32.04|112.14
Yangjiang||CN|21.86|111.96
Yixing||CN|31.36|119.82
Pimpri||IN|18.62|73.81
Da Nang||VN|16.07|108.22
Amman||JO|31.96|35.95
Budta||PH|7.20|124.44
Belgrade||RS|44.80|20.47
Biên Hòa|bien hoa|VN|10.94|106.82
Qingpu||CN|31.15|121.11
Montevideo||UY|-34.90|-56.19
Xuchang||CN|34.03|113.86
Kalyān|kalyan|IN|19.24|73.14
Zigong||CN|29.34|104.78
Nizhniy Novgorod||RU|56.33|44.00
Jepara||ID|-6.59|110.67
Maputo||MZ|-25.97|32.58
Xuzhou||CN|34.20|117.28
Dammam||SA|26.43|50.10
Ra’s Bayrūt|ras bayrut|LB|33.90|35.48
Neijiang||CN|29.58|105.06
Shiraz||IR|29.61|52.53
Heshan||CN|28.57|112.35
Dombivali||IN|19.22|73.08
Kananga||CD|-5.90|22.42
Kazan||RU|55.79|49.12
Jining||CN|35.41|116.58
Barquisimeto||VE|10.06|-69.36
Shubrā al Khaymah|shubra al khaymah|EG|30.13|31.25
Putuo||CN|31.25|121.39
Port-au-Prince||HT|18.54|-72.34
Suwon||KR|37.29|127.01
Xinyang||CN|32.12|114.07
Liaocheng||CN|36.45|116.00
Jinzhong||CN|37.68|112.75
Callao||PE|-12.05|-77.13
Meerut||IN|28.98|77.71
Virār|virar|IN|19.46|72.81
Nowrangapur||IN|19.23|82.55
Karbala||IQ|32.62|44.02
Changzhi||CN|36.18|113.11
Tianshui||CN|34.58|105.74
Sadr City||IQ|33.39|44.46
Yangpu||CN|31.26|121.52
Mombasa||KE|-4.05|39.66
Mandalay||MM|21.97|96.08
Srinagar||IN|34.09|74.81
Barranquilla||CO|10.97|-74.78
Chelyabinsk||RU|55.16|61.43
Mérida|merida|MX|20.97|-89.62
Hiroshima||JP|34.40|132.45
Santiago de los Caballeros||DO|19.45|-70.69
Shymkent||KZ|42.31|69.60
Weinan||CN|34.50|109.51
Ghāziābād|ghaziabad|IN|28.67|77.44
Matola||MZ|-25.96|32.46
Dhanbad||IN|23.80|86.43
Arequipa||PE|-16.40|-71.54
Hong Kong Island||HK|22.26|114.18
Fes||MA|34.03|-5.00
Gustavo Adolfo Madero||MX|19.49|-99.11
Nouakchott||MR|18.09|-15.98
Kisangani||CD|0.52|25.19
Jiaxing||CN|30.75|120.75
Aurangabad||IN|19.88|75.34
Zhongwei||CN|37.51|105.19
Omsk||RU|54.99|73.37
Pikine||SN|14.76|-17.39
Guarulhos||BR|-23.46|-46.53
Pekanbaru||ID|0.52|101.44
Panjin||CN|41.12|122.07
Bandar Lampung||ID|-5.43|105.26
Prague||CZ|50.09|14.42
Varanasi||IN|25.32|83.01
Jiujiang||CN|29.70|116.00
Samara||RU|53.21|50.14
Aba||NG|5.11|7.37
Amritsar||IN|31.62|74.88
Birmingham||GB|52.48|-1.90
Copenhagen||DK|55.68|12.57
Sofia||BG|42.70|23.32
Anyang||CN|36.10|114.38
Yerevan||AM|40.18|44.51
Luohu District||CN|22.55|114.13
Vijayawada||IN|16.51|80.65
Fengxiang||CN|30.86|121.47
Bijie||CN|27.30|105.29
Monterrey||MX|25.68|-100.32
Kigali||RW|-1.95|30.06
Rostov-on-Don||RU|47.22|39.71
Zhuzhou||CN|27.83|113.15
Malingao||PH|7.16|124.47
Touba||SN|14.86|-15.88
Ufa||RU|54.74|55.97
Ranchi||IN|23.34|85.31
Shangrao||CN|28.45|117.94
Lilongwe||MW|-13.97|33.79
Huaibei||CN|33.97|116.79
Maiduguri||NG|11.85|13.16
Xuhui||CN|31.20|121.45
Meishan||CN|30.04|103.84
Mwanza||TZ|-2.52|32.90
Ulsan||KR|35.54|129.32
Sendai||JP|38.27|140.87
Krasnoyarsk||RU|56.04|92.93
Fuzhou||CN|27.96|116.33
Guigang||CN|23.12|109.59
Oslo||NO|59.91|10.75
Jabalpur||IN|23.17|79.95
Ilorin||NG|8.50|4.54
Aden||YE|12.78|45.04
Bogor||ID|-6.59|106.79
Ciudad Nezahualcoyotl||MX|19.40|-99.01
Hengyang||CN|26.89|112.62
Prayagraj||IN|25.44|81.84
Trujillo||PE|-8.12|-79.03
Visakhapatnam||IN|17.68|83.20
Goyang-si||KR|37.66|126.83
Yulin||CN|22.63|110.15
Jodhpur||IN|26.27|73.01
Gwalior||IN|26.23|78.17
Jingzhou||CN|30.35|112.19
Gqeberha||ZA|-33.96|25.61
Tbilisi||GE|41.69|44.83
Voronezh||RU|51.67|39.19
Xinxiang||CN|35.19|113.80
Yichun||CN|27.83|114.40
Sokoto||NG|13.06|5.24
Jos||NG|9.93|8.89
Tangier||MA|35.77|-5.80
Teni||IN|10.01|77.48
Xianyang||CN|34.34|108.70
Mexicali||MX|32.63|-115.45
Pointe-Noire||CG|-4.78|11.86
Maceió|maceio|BR|-9.67|-35.74
Campinas||BR|-22.91|-47.06
Sanya||CN|18.25|109.51
Rangpur||BD|25.75|89.25
Kirkuk||IQ|35.47|44.39
Ashgabat||TM|37.95|58.38
Shaoguan||CN|24.80|113.58
Howrah||IN|22.58|88.32
Raipur||IN|21.23|81.63
Changwon||KR|35.23|128.68
Longyan||CN|25.07|117.02
Köln|koln|DE|50.93|6.95
Dublin||IE|53.33|-6.25
Tiruchirappalli||IN|10.82|78.70
Yongzhou||CN|26.42|111.61
Brussels||BE|50.85|4.35
Zamboanga||PH|6.91|122.07
Ottawa||CA|45.41|-75.70
Huzhou||CN|30.87|120.09
Volgograd||RU|48.71|44.50
Khartoum North||SD|15.65|32.53
Edmonton||CA|53.55|-113.47
Odesa||UA|46.49|30.74
Wuwei||CN|37.93|102.63
Jacksonville||US|30.33|-81.66
Fort Worth||US|32.73|-97.32
Hanzhong||CN|33.08|107.02
Hezhou||CN|24.40|111.57
Pest||HU|47.50|19.08
Kota||IN|25.18|75.84
Zhu Cheng City||CN|36.00|119.40
Shivaji Nagar||IN|18.53|73.85
Dongying||CN|37.46|118.49
Luzhou||CN|28.89|105.43
San Jose||US|37.34|-121.89
Sholapur||IN|17.67|75.91
Marrakesh||MA|31.63|-8.00
Guatemala City||GT|14.64|-90.51
Meizhou||CN|24.29|116.12
Yueyang||CN|29.37|113.09
Laiwu||CN|36.19|117.66
Benxi||CN|41.29|123.77
Esenyurt||TR|41.03|28.68
Perm||RU|58.01|56.25
Zaria||NG|11.11|7.72
Kennedy||CO|4.62|-74.15
Chiba||JP|35.60|140.12
Pingdingshan||CN|33.73|113.32
Ciudad Guayana||VE|8.35|-62.64
Sargodha||PK|32.09|72.67
Austin||US|30.27|-97.74
Managua||NI|12.13|-86.25
Bengbu||CN|32.94|117.36
Salé|sale|MA|34.05|-6.80
Jerusalem||IL|31.77|35.22
Chandigarh||IN|30.74|76.79
Dnipro||UA|48.47|35.04
Cebu City||PH|10.32|123.89
Sanhe||CN|39.98|117.07
Tiruppur||IN|11.12|77.35
Guwahati||IN|26.18|91.75
Xiangtan||CN|27.85|112.90
Linfen||CN|36.09|111.52
Victoria||HK|22.29|114.14
Zhenjiang||CN|32.21|119.46
Enugu||NG|6.44|7.50
Rosario||AR|-32.95|-60.64
Sulţānah|sultanah|SA|24.49|39.59
Huludao||CN|40.75|120.84
Hubballi||IN|15.35|75.13
Padang||ID|-0.95|100.35
Kitakyushu||JP|33.85|130.85
Taiz||YE|13.58|44.02
Setagaya||JP|35.64|139.65
Kingston||JM|18.00|-76.79
Jing’an|jingan|CN|31.22|121.42
Baoshan||CN|25.12|99.16
Rui’an|ruian|CN|27.78|120.66
Chihuahua||MX|28.64|-106.09
Nay Pyi Taw||MM|19.75|96.13
Eskişehir|eskisehir|TR|39.78|30.52
Mysuru||IN|12.30|76.64
Salem||IN|11.65|78.16
São Luís|sao luis|BR|-2.53|-44.30
Seongnam-si||KR|37.44|127.14
Cartagena||CO|10.40|-75.49
Antipolo||PH|14.63|121.12
Columbus||US|39.96|-83.00
Sialkot||PK|32.49|74.53
Charlotte||US|35.23|-80.84
Laibin||CN|23.75|109.22
Warri||NG|5.52|5.75
Naples||IT|40.85|14.27
Xiaogan||CN|30.93|113.92
Campo Grande||BR|-20.44|-54.65
Ziyang||CN|30.12|104.65
Bobo-Dioulasso||BF|11.18|-4.29
Bahawalpur||PK|29.40|71.68
Quzhou||CN|28.96|118.87
Blantyre||MW|-15.78|35.01
Donetsk||UA|48.02|37.80
Abū Ghurayb|abu ghurayb|IQ|33.31|44.18
Qom||IR|34.64|50.88
Bishkek||KG|42.87|74.59
Zaozhuang||CN|34.86|117.55
Krasnodar||RU|45.05|38.98
Natal||BR|-5.79|-35.21
Pingxiang||CN|27.62|113.85
Malang||ID|-7.98|112.63
Cancún|cancun|MX|21.17|-86.85
Indianapolis||US|39.77|-86.16
Gurugram||IN|28.46|77.03
Bhubaneswar||IN|20.27|85.83
Zhoushan||CN|29.99|122.20
Qiqihar||CN|47.34|123.96
Mulenvos||AO|-8.87|13.33
Sulaymaniyah||IQ|35.56|45.43
Marseille||FR|43.30|5.38
Puning||CN|23.31|116.17
Bhiwandi||IN|19.30|73.06
Soshanguve||ZA|-25.47|28.10
Teresina||BR|-5.09|-42.80
Ankang||CN|32.68|109.02
Jalandhar||IN|31.33|75.58
Rotterdam||NL|51.92|4.48
Langfang||CN|39.52|116.71
Viana||AO|-8.91|13.37
Jiaozuo||CN|35.24|113.24
Samarinda||ID|-0.49|117.15
Rohini||IN|28.74|77.07
Wanxian||CN|30.82|108.37
Guang’an|guangan|CN|30.47|106.64
Johor Bahru||MY|1.47|103.76
Arifwala||PK|30.29|73.07
Pasig City||PH|14.59|121.06
Cheongju-si||KR|36.64|127.49
Kanayannur||IN|9.97|76.27
Tegucigalpa||HN|14.08|-87.21
Bucheon-si||KR|37.50|126.78
Thanh Hóa|thanh hoa|VN|19.80|105.77
Turin||IT|45.07|7.69
Al Ain City||AE|24.19|55.76
Libreville||GA|0.39|9.45
Saratov||RU|51.54|45.99
Ulan Bator||MN|47.91|106.88
Weihai||CN|37.51|122.11
Takeo||KH|10.99|104.78
Nova Iguaçu|nova iguacu|BR|-22.76|-43.45
Cochabamba||BO|-17.38|-66.16
Ahvaz||IR|31.32|48.68
Vientiane||LA|17.97|102.60
Zhabei||CN|31.26|121.46
Xinyu||CN|27.80|114.93
Pietermaritzburg||ZA|-29.62|30.39
Yibin||CN|28.76|104.64
Naucalpan de Juárez|naucalpan de juarez|MX|19.48|-99.24
Kampung Baru Subang||MY|3.15|101.53
Bouaké|bouake|CI|7.69|-5.03
Taicang||CN|31.45|121.09
San Francisco||US|37.77|-122.42
Sakai||JP|34.58|135.47
Valencia||ES|39.47|-0.38
Jinshan||CN|30.84|121.29
Chenzhou||CN|25.80|113.03
Duque de Caxias||BR|-22.79|-43.31
João Pessoa|joao pessoa|BR|-7.12|-34.86
Bukavu||CD|-2.49|28.84
Kraków|krakow|PL|50.06|19.94
Barcelona||VE|10.14|-64.69
Bangui||CF|4.36|18.55
Hermosillo||MX|29.09|-110.97
Bhayandar||IN|19.30|72.85
Culiacán|culiacan|MX|24.80|-107.39
Petaling Jaya||MY|3.11|101.61
Anqing||CN|30.51|117.05
Oran||DZ|35.70|-0.64
Freetown||SL|8.49|-13.24
San Pedro Sula||HN|15.51|-88.03
Narela||IN|28.85|77.09
Xingtai||CN|37.06|114.49
Niigata||JP|37.92|139.04
Muscat||OM|23.58|58.41
Zarqa||JO|32.07|36.09
Çankaya|cankaya|TR|39.92|32.86
Küçükçekmece|kucukcekmece|TR|40.99|28.77
Hamamatsu||JP|34.70|137.73
Kolwezi||CD|-10.71|25.47
Vinh||VN|18.67|105.69
Thiruvananthapuram||IN|8.49|76.95
Zhaotong||CN|27.32|103.72
Panzhihua||CN|26.59|101.71
Chuzhou||CN|32.32|118.30
Seattle||US|47.61|-122.33
Port Said||EG|31.27|32.30
Cúcuta|cucuta|CO|7.91|-72.50
Homs||SY|34.72|36.73
Xuancheng||CN|30.95|118.76
Ibb||YE|13.97|44.18
Tasikmalaya||ID|-7.33|108.22
Nampula||MZ|-15.12|39.27
Shangyu||CN|30.02|120.87
Bujumbura||BI|-3.38|29.36
Tyumen||RU|57.15|65.53
Erzurum||TR|39.91|41.28
Anshun||CN|26.25|105.93
Dodoma||TZ|-6.17|35.74
Rajshahi||BD|24.37|88.60
Dera Ismail Khan||PK|31.83|70.90
Sorocaba||BR|-23.50|-47.46
Wuzhou||CN|23.48|111.29
Ipoh||MY|4.58|101.08
Qinhuangdao||CN|39.94|119.59
Benghazi||LY|32.11|20.07
Alīgarh|aligarh|IN|27.88|78.07
Shaoyang||CN|27.24|111.46
Malatya||TR|38.35|38.32
Winnipeg||CA|49.88|-97.15
Ōta|ota|JP|35.56|139.72
Andijon||UZ|40.78|72.35
Bareilly||IN|28.37|79.43
Buraydah||SA|26.33|43.97
São Bernardo do Campo|sao bernardo do campo|BR|-23.69|-46.56
Hegang||CN|47.35|130.29
Morelia||MX|19.70|-101.18
Riga||LV|56.95|24.11
Amsterdam||NL|52.37|4.89
Cagayan de Oro||PH|8.48|124.65
Ma’anshan|maanshan|CN|31.69|118.51
Shah Alam||MY|3.09|101.53
Bağcılar|bagcilar|TR|41.04|28.86
Shizuishan||CN|38.98|106.39
Kumamoto||JP|32.81|130.69
Oyo||NG|7.85|3.93
Serang||ID|-6.12|106.15
Torreón|torreon|MX|25.54|-103.42
Deyang||CN|31.13|104.38
Abeokuta||NG|7.16|3.35
Al Ḩudaydah|al hudaydah|YE|14.80|42.95
Yangquan||CN|37.86|113.56
Akure||NG|7.25|5.19
Denver||US|39.74|-104.98
Osasco||BR|-23.53|-46.79
Kikolo||AO|-8.78|13.33
Maianga||AO|-8.85|13.24
São José dos Campos|sao jose dos campos|BR|-23.18|-45.89
Álvaro Obregón|alvaro obregon|MX|19.36|-99.20
Aihara||JP|35.60|139.32
Evaton||ZA|-26.53|27.85
Valenzuela||PH|14.70|120.97
Muzaffarābād|muzaffarabad|PK|34.37|73.47
Okayama||JP|34.65|133.93
San Luis Potosí|san luis potosi|MX|22.15|-100.97
Aguascalientes||MX|21.88|-102.28
General Santos||PH|6.11|125.17
Zhumadian||CN|32.98|114.03
Morādābād|moradabad|IN|28.84|78.78
Sagamihara||JP|35.57|139.24
Mississauga||CA|43.58|-79.66
Lviv||UA|49.84|24.02
Namangan||UZ|41.00|71.67
Zaporizhzhya||UA|47.85|35.12
Zanzibar||TZ|-6.16|39.20
Saltillo||MX|25.43|-100.98
Latakia||SY|35.53|35.79
Subang Jaya||MY|3.04|101.58
Warangal||IN|18.00|79.58
Paranaque City||PH|14.48|121.02
Tolyatti||RU|53.53|49.35
Santo Domingo Oeste||DO|18.50|-70.00
Santo Domingo Este||DO|18.49|-69.85
Dhārāvi|dharavi|IN|19.05|72.87
Battagram||PK|34.68|73.02
Suez||EG|29.97|32.53
Changzhi||CN|35.21|111.74
Ribeirão Preto|ribeirao preto|BR|-21.18|-47.81
Agadir||MA|30.42|-9.60
Edogawe||JP|35.69|139.87
Sarajevo||BA|43.85|18.36
Balikpapan||ID|-1.27|116.83
Adachi||JP|35.76|139.81
Changning||CN|31.22|121.42
Bauchi||NG|10.31|9.84
Shizuoka||JP|34.98|138.38
Tunis||TN|36.82|10.17
Zhangjiakou||CN|40.78|114.87
Washington||US|38.90|-77.04
Nashville||US|36.17|-86.78
Fuxin||CN|42.02|121.66
Ta’if|taif|SA|21.27|40.42
Changsha||CN|22.38|112.68
Huangshi||CN|30.25|115.05
Liaoyang||CN|41.27|123.17
Hlaingthaya||MM|16.85|96.07
Beira||MZ|-19.84|34.84
Hongkou||CN|31.25|121.49
Zaragoza||ES|41.66|-0.88
Sevilla||ES|37.38|-5.97
Baise||CN|23.89|106.63
Pontianak||ID|-0.03|109.33
Situbondo||ID|-7.71|114.01
Agege||NG|6.62|3.33
Binzhou||CN|37.37|118.02
Oklahoma City||US|35.47|-97.52
Yuncheng||CN|35.02|110.99
Dezhou||CN|37.45|116.37
Dushanbe||TJ|38.54|68.78
Cotonou||BJ|6.37|2.42
El Paso||US|31.76|-106.49
Gorakhpur||IN|26.77|83.37
Guadalupe||MX|25.68|-100.26
Wrocław|wroclaw|PL|51.10|17.03
Denpasar||ID|-8.65|115.22
Guntur||IN|16.30|80.46
Katsina||NG|12.99|7.60
Sanmenxia||CN|34.78|111.19
E’zhou|ezhou|CN|30.40|114.89
Madīnat an Naşr|madinat an nasr|EG|30.07|31.30
Camama||AO|-8.94|13.27
Tabuk||SA|28.40|36.57
Kitwe||ZM|-12.80|28.21
Bulawayo||ZW|-20.15|28.58
Mudanjiang||CN|44.55|129.63
Aracaju||BR|-10.91|-37.07
Athens||GR|37.98|23.73
Zagreb||HR|45.81|15.98
Leshan||CN|29.56|103.76
Santo André|santo andre|BR|-23.66|-46.54
Vancouver||CA|49.25|-123.12
Rizhao||CN|35.41|119.53
Helsinki||FI|60.17|24.94
Cheonan||KR|36.81|127.15
Acapulco de Juárez|acapulco de juarez|MX|16.85|-99.91
Banjarmasin||ID|-3.32|114.59
Puducherry||IN|11.93|79.83
Suining||CN|30.51|105.57
Brampton||CA|43.68|-79.77
Golfe||AO|-8.87|13.26
Puyang||CN|35.76|115.04
Soacha||CO|4.58|-74.22
Boston||US|42.36|-71.06
Tlalnepantla||MX|19.54|-99.20
Jājmau|jajmau|IN|26.43|80.41
Portland||US|45.52|-122.68
Calumbo||AO|-9.15|13.42
Tlaquepaque||MX|20.64|-103.29
Frankfurt am Main||DE|50.12|8.68
Macau||MO|22.20|113.55
Palermo||IT|38.12|13.36
Izhevsk||RU|56.85|53.20
Colombo||LK|6.94|79.85
Maturín|maturin|VE|9.75|-63.18
Amravati||IN|20.93|77.75
Detroit||US|42.33|-83.05
Osogbo||NG|7.77|4.56
Honchō|honcho|JP|35.70|139.99
Bikaner||IN|28.02|73.31
Jaboatão dos Guararapes|jaboatao dos guararapes|BR|-8.11|-35.01
Hoji ya Henda||AO|-8.81|13.29
Las Vegas||US|36.17|-115.14
New South Memphis||US|35.09|-90.06
Hwaseong-si||KR|37.21|126.82
Gold Coast||AU|-28.00|153.43
Łódź|lodz|PL|51.77|19.47
Jeonju||KR|35.82|127.15
Chongming||CN|31.62|121.70
Al Aḩmadī|al ahmadi|KW|29.08|48.08
Cuenca||EC|-2.90|-79.00
Chisinau||MD|47.01|28.86
Likasi||CD|-10.98|26.74
Jambi City||ID|-1.60|103.62
Hebi||CN|35.73|114.29
Comilla||BD|23.46|91.19
Tshikapa||CD|-6.42|20.80
Chunian||PK|30.97|73.98
Kochi||IN|9.94|76.26
Memphis||US|35.15|-90.05
Jingmen||CN|31.03|112.20
Barnaul||RU|53.36|83.73
Dandong||CN|40.13|124.39
Piura||PE|-5.18|-80.66
Bhilai||IN|21.21|81.43
Ndola||ZM|-12.96|28.64
Contagem||BR|-19.93|-44.05
Ulyanovsk||RU|54.33|48.39
Djibouti||DJ|11.59|43.15
Glasgow||GB|55.87|-4.26
Panshan||CN|41.19|122.05
Louisville||US|38.25|-85.76
Irkutsk||RU|52.30|104.29
Ansan-si||KR|37.32|126.82
Al Mansurah||EG|31.04|31.38
Kermanshah||IR|34.31|47.06
Feira de Santana||BR|-12.27|-38.97
Jiaozhou||CN|36.28|120.00
Düsseldorf|dusseldorf|DE|51.22|6.78
Suizhou||CN|31.71|113.36
Villa Nueva||GT|14.53|-90.59
Khabarovsk||RU|48.46|135.10
Cuiabá|cuiaba|BR|-15.60|-56.10
Arusha||TZ|-3.37|36.68
Las Piñas|las pinas|PH|14.45|120.98
Chizhou||CN|30.66|117.48
Coyoacán|coyoacan|MX|19.35|-99.16
Stuttgart||DE|48.78|9.18
Ya'an|yaan|CN|29.99|103.00
Cuttack||IN|20.46|85.88
Borivli||IN|19.23|72.86
Chiclayo||PE|-6.77|-79.85
Yaroslavl||RU|57.63|39.87
Gothenburg||SE|57.71|11.97
Kawaguchi||JP|35.81|139.71
Bukit Rahman Putra||MY|3.22|101.56
Jhang Sadr||PK|31.27|72.32
Ha'il|hail|SA|27.52|41.69
Bhavnagar||IN|21.76|72.15
Benoni||ZA|-26.19|28.32
Vladivostok||RU|43.11|131.87
Jinzhou||CN|41.11|121.14
Tuxtla||MX|16.75|-93.12
Kryvyy Rih||UA|47.91|33.39
Sanming||CN|26.25|117.62
Islamabad||PK|33.72|73.04
Sāngli|sangli|IN|16.85|74.56
Jamnagar||IN|22.47|70.07
Lubango||AO|-14.92|13.49
Pokhara||NP|28.27|83.97
Shuangyashan||CN|46.68|131.13
Borama||SO|9.94|43.18
Pallabi||BD|23.82|90.37
Luancheng||CN|37.88|114.65
Makhachkala||RU|42.98|47.50
Anyang-si||KR|37.39|126.93
Huambo||AO|-12.78|15.74
Samarkand||UZ|39.65|66.96
Mengzi||CN|23.37|103.38
Kagoshima||JP|31.57|130.55
Mukalla||YE|14.54|49.12
Rasht||IR|37.28|49.59
Mar del Plata||AR|-38.00|-57.56
Essen||DE|51.46|7.01
Al Maḩallah al Kubrá|al mahallah al kubra|EG|30.97|31.17
Málaga|malaga|ES|36.72|-4.42
Shekhupura||PK|31.71|73.99
Yingkou||CN|40.66|122.23
Zhangzhou||CN|24.51|117.66
Reynosa||MX|26.08|-98.28
Thuận An|thuan an|VN|10.92|106.71
Dortmund||DE|51.51|7.47
Suginami||JP|36.20|140.28
Baltimore||US|39.29|-76.61
Itabashi||JP|35.75|139.71
New Kingston||JM|18.01|-76.78
Pelentong||MY|1.52|103.82
Cimahi||ID|-6.87|107.54
Londrina||BR|-23.31|-51.16
Bucaramanga||CO|7.12|-73.12
Genoa||IT|44.40|8.94
Hachiōji|hachioji|JP|35.66|139.32
Malacca||MY|2.20|102.24
Nha Trang||VN|12.25|109.19
Kerman||IR|30.28|57.08
Orūmīyeh|orumiyeh|IR|37.55|45.08
Bahçelievler|bahcelievler|TR|41.00|28.86
Tanta||EG|30.79|31.00
Jammu||IN|32.74|74.86
Iskandar Puteri||MY|1.39|103.62
Calamba||PH|14.21|121.17
Tlalpan||MX|19.30|-99.16
Herāt|herat|AF|34.35|62.20
Gujrat||PK|32.57|74.08
Tomsk||RU|56.50|84.98
Umraniye||TR|41.02|29.12
Shihezi||CN|44.30|86.04
South Boston||US|42.33|-71.05
Nakuru||KE|-0.31|36.07
Hamilton||CA|43.25|-79.85
Irbid||JO|32.56|35.85
Manchester||GB|53.48|-2.24
Kota Bharu||MY|6.12|102.24
Surrey||CA|49.11|-122.83
Meknes||MA|33.89|-5.55
Puente Alto||CL|-33.61|-70.58
Nyala||SD|12.05|24.88
Dresden||DE|51.05|13.74
Orenburg||RU|51.77|55.10
Albuquerque||US|35.08|-106.65
Bokāro|bokaro|IN|23.67|86.15
Asmara||ER|15.34|38.93
Sukkur||PK|27.70|68.86
Uberlândia|uberlandia|BR|-18.92|-48.28
Milwaukee||US|43.04|-87.91
Chợ Lớn|cho lon|VN|10.75|106.65
Wenchang||CN|19.55|110.80
Ile-Ife||NG|7.48|4.56
Gombe||NG|10.29|11.17
Hamhŭng|hamhung|KP|39.92|127.54
Kemerovo||RU|55.35|86.10
Nasiriyah||IQ|31.06|46.26
Bloemfontein||ZA|-29.12|26.21
Sheffield||GB|53.38|-1.47
Santiago de Cuba||CU|20.02|-75.82
Siping||CN|43.16|124.38
Cuautitlán Izcalli|cuautitlan izcalli|MX|19.64|-99.22
Benguela||AO|-12.58|13.40
Chuxiong||CN|25.04|101.55
Balbala||DJ|11.56|43.11
Huaihua||CN|27.56|110.00
Muntinlupa||PH|14.39|121.05
Bình Thạnh|binh thanh|VN|10.81|106.71
Zahedan||IR|29.50|60.86
Banqiao||TW|25.01|121.47
Nanded||IN|19.16|77.31
Kozhikode||IN|11.25|75.78
Ulanqab||CN|40.99|113.13
Cabinda||AO|-5.56|12.19
Ajegunle||NG|6.45|3.33
Pristina||XK|42.67|21.17
Jiamusi||CN|46.80|130.31
Korla||CN|41.76|86.15
Kolhāpur|kolhapur|IN|16.70|74.23
Porto Velho||BR|-8.76|-63.90
San Miguel de Tucumán|san miguel de tucuman|AR|-26.82|-65.21
Kuantan||MY|3.81|103.33
Sevastopol||UA|44.61|33.52
Nellore||IN|14.45|79.99
Mirpur Model Thana||BD|23.81|90.36
Bremen||DE|53.08|8.81
Wanning||CN|18.80|110.38
Owerri||NG|5.48|7.03
Kota Kuala Muda||MY|5.59|100.37
Sungai Petani||MY|5.65|100.49
Xinzhou||CN|38.41|112.73
Kotō|koto|JP|32.78|130.75
Kalaburagi||IN|17.34|76.84
Tucson||US|32.22|-110.93
Selayang Baru Utara||MY|3.25|101.67
Vilnius||LT|54.69|25.28
Ajmer||IN|26.45|74.64
Pingdu||CN|36.78|119.95
Fresno||US|36.75|-119.77
Mbeya||TZ|-8.90|33.45
Juiz de Fora||BR|-21.76|-43.35
Calabar||NG|4.96|8.33
Oujda||MA|34.68|-1.91
Novokuznetsk||RU|53.76|87.14
Ryazan’|ryazan|RU|54.63|39.70
Ji’an|jian|CN|27.12|114.98
Sahiwal||PK|31.97|72.33
Sahiwal||PK|30.67|73.10
Mersin||TR|36.81|34.64
Nilüfer|nilufer|TR|40.21|28.92
Leeds||GB|53.80|-1.55
Poznań|poznan|PL|52.41|16.93
Guli||CN|28.88|120.03
Aqsu||CN|41.18|80.28
Ebute Ikorodu||NG|6.60|3.49
Tanggu||CN|39.02|117.65
Pasir Gudang||MY|1.46|103.91
Astrakhan||RU|46.35|48.04
Okara||PK|30.81|73.45
Nansana||UG|0.36|32.53
Kimhae||KR|35.23|128.88
Ar Raqqah||SY|35.95|39.01
Québec|quebec|CA|46.81|-71.21
Cuauhtémoc|cuauhtemoc|MX|19.45|-99.15
Shangluo||CN|33.87|109.93
Himeji||JP|34.82|134.70
Ibagué|ibague|CO|4.44|-75.20
Antwerp||BE|51.22|4.40
Assiut||EG|27.18|31.18
Hamadān|hamadan|IR|34.80|48.51
Qionghai||CN|19.24|110.46
Cangzhou||CN|38.31|116.85
Mohammadpur||BD|24.90|88.53
Surakarta||ID|-7.56|110.83
San Salvador||SV|13.69|-89.19
Beihai||CN|21.48|109.12
Van||TR|38.49|43.38
Sacramento||US|38.58|-121.49
Thủ Đức|thu duc|VN|10.85|106.77
Üsküdar|uskudar|TR|41.02|29.01
Penza||RU|53.20|45.01
Mazār-e Sharīf|mazar-e sharif|AF|36.71|67.11
Kandahār|kandahar|AF|31.61|65.71
Hengshui||CN|37.74|115.68
Dehradun||IN|30.32|78.03
Erode||IN|11.34|77.73
Lyon||FR|45.75|4.85
Salta||AR|-24.81|-65.42
Serra||BR|-20.13|-40.31
Esenler||TR|41.04|28.88
Daxing’anling|daxinganling|CN|52.33|124.71
Qui Nhon||VN|13.78|109.22
Al Fayyum||EG|29.31|30.84
Durgapur||IN|23.52|87.31
Utsunomiya||JP|36.57|139.88
Victoria de Durango||MX|24.02|-104.66
Lisbon||PT|38.73|-9.15
Rahim Yar Khan||PK|28.42|70.30
Ulhasnagar||IN|19.22|73.15
Guangyuan||CN|32.44|105.82
Loni||IN|28.75|77.29
Siliguri||IN|26.71|88.43
Nuremberg||DE|49.45|11.08
Ujjain||IN|23.18|75.78
Hannover||DE|52.37|9.73
Edinburgh||GB|55.95|-3.20
Macapá|macapa|BR|0.04|-51.07
Xianning||CN|29.84|114.32
Toulouse||FR|43.60|1.44
Thembisa||ZA|-26.00|28.23
Carrefour||HT|18.53|-72.40
Matsuyama||JP|33.84|132.77
Bilimora||IN|20.77|72.96
Kasur||PK|31.12|74.45
Atlanta||US|33.75|-84.39
Aparecida de Goiânia|aparecida de goiania|BR|-16.82|-49.24
Heroica Matamoros||MX|25.88|-97.50
Makati City||PH|14.55|121.03
Buda||HU|47.50|19.03
Tonghua||CN|41.72|125.93
Mianzhu, Deyang, Sichuan||CN|31.34|104.22
Naberezhnyye Chelny||RU|55.74|52.42
Lipetsk||RU|52.59|39.55
Kikwit||CD|-5.04|18.82
Florianópolis|florianopolis|BR|-27.60|-48.55
Banan||CN|29.38|106.54
Newcastle||AU|-32.93|151.78
Tuen Mun||HK|22.39|113.97
Zhangye||CN|38.93|100.45
Kirov||RU|58.60|49.66
Kashgar||CN|39.47|75.99
Mukim Pulai||MY|1.53|103.67
Najrān|najran|SA|17.49|44.13
Karol Bāgh|karol bagh|IN|28.65|77.19
Zhoukou||CN|33.63|114.63
Leipzig||DE|51.34|12.37
Pingliang||CN|35.54|106.69
Huangpu||CN|31.24|121.48
Kalininskiy||RU|60.00|30.39
Duisburg||DE|51.43|6.77
Āsansol|asansol|IN|23.68|86.98
Arāk|arak|IR|34.09|49.70
Maipú|maipu|CL|-33.51|-70.77
Homyel'|homyel|BY|52.43|30.98
Aktobe||KZ|50.28|57.21
Kota Kinabalu||MY|5.97|116.07
Talatona||AO|-8.92|13.19
Kampung Larkin Lama||MY|1.50|103.74
Kota Damansara||MY|3.15|101.58
Jalalpur Pirwala||PK|29.51|71.22
Mangaluru||IN|12.92|74.86
Zhucheng||CN|35.99|119.40
Santa Marta||CO|11.24|-74.19
Matsudo||JP|35.78|139.90
Hāthazāri|hathazari|BD|22.51|91.81
Lapu-Lapu City||PH|10.31|123.95
Karagandy||KZ|49.80|73.10
Loudi||CN|27.73|111.99
Liverpool||GB|53.41|-2.98
Ichikawa||JP|35.73|139.91
Bāndarban|bandarban|BD|22.20|92.22
Sha Tin||HK|22.38|114.18
Dera Ghazi Khan||PK|30.05|70.64
Higashiosaka||JP|34.67|135.58
Pindi Bhattian||PK|31.90|73.27
Cheboksary||RU|56.13|47.25
Pohang||KR|36.03|129.36
Shanwei||CN|22.78|115.35
Montería|monteria|CO|8.75|-75.88
Ruiru||KE|-1.15|36.96
Valledupar||CO|10.47|-73.25
Belagavi||IN|15.85|74.50
Ajman||AE|25.40|55.48
Jianshui||CN|24.28|101.22
Sancaktepe||TR|41.00|29.23
Port Sudan||SD|19.62|37.22
Toluca||MX|19.29|-99.65
Ciudad López Mateos|ciudad lopez mateos|MX|19.56|-99.26
Al Khuşūş|al khusus|EG|30.15|31.32
Jeju City||KR|33.51|126.52
Gdańsk|gdansk|PL|54.35|18.65
Miami||US|25.77|-80.19
Omaha||US|41.26|-95.94
Nishinomiya||JP|34.72|135.33
Masina||CD|-4.38|15.39
Sahāranpur|saharanpur|IN|29.97|77.55
Vellore||IN|12.92|79.13
Kurashiki||JP|34.58|133.77
Campos dos Goytacazes||BR|-21.75|-41.33
Angeles City||PH|15.15|120.58
Bhātpāra|bhatpara|IN|22.87|88.40
Jijiga||ET|9.35|42.80
Tula||RU|54.20|37.62
Najaf||IQ|32.03|44.35
Raleigh||US|35.77|-78.64
Imus||PH|14.43|120.94
Xichang||CN|27.90|102.26
Malegaon||IN|20.55|74.53
São José do Rio Preto|sao jose do rio preto|BR|-20.82|-49.38
Karabağlar|karabaglar|TR|38.38|27.13
Okene||NG|7.55|6.24
Uijeongbu-si||KR|37.74|127.05
Bristol||GB|51.46|-2.60
East London||ZA|-33.02|27.91
Chéngguān Qū|chengguan qu|CN|29.64|91.04
Yazd||IR|31.90|54.37
Hargeysa||SO|9.56|44.06
Ōita|oita|JP|33.23|131.60
Jincheng||CN|35.50|112.83
Taoyuan||TW|24.99|121.30
Eldoret||KE|0.52|35.27
Kansas City||US|39.10|-94.58
Yan’an|yanan|CN|36.60|109.49
Kaliningrad||RU|54.71|20.51
Skopje||MK|42.00|21.43
Kupang||ID|-10.17|123.61
Vereeniging||ZA|-26.67|27.93
The Hague||NL|52.08|4.30
Long Beach||US|33.77|-118.19
Gaya||IN|24.80|85.00
Iloilo||PH|10.70|122.56
Shouguang||CN|36.88|118.74
Jingdezhen||CN|29.29|117.21
Murcia||ES|37.99|-1.13
Mesa||US|33.42|-111.82
Halifax||CA|44.64|-63.58
Morogoro||TZ|-6.82|37.66
Marikina City||PH|14.65|121.11
Kenitra||MA|34.26|-6.58
Seeb||OM|23.67|58.19
Jiaojiang||CN|28.70|121.47
Cilegon||ID|-6.01|106.05
Mykolayiv||UA|46.98|31.99
Fukuyama||JP|34.48|133.37
Staten Island||US|40.56|-74.14
Nanping||CN|26.64|118.17
Pereira||CO|4.81|-75.69
Ciudad Apodaca||MX|25.78|-100.19
São João de Meriti|sao joao de meriti|BR|-22.80|-43.37
Ambattur||IN|13.10|80.16
Belford Roxo||BR|-22.76|-43.40
Kanazawa||JP|36.60|136.62
Gonder||ET|12.60|37.47
Mandaluyong City||PH|14.58|121.04
Mixco||GT|14.63|-90.61
Longshan||CN|42.89|125.14
Ikare||NG|7.53|5.75
Nova Vida||AO|-8.91|13.22
Vũng Tàu|vung tau|VN|10.35|107.08
Maracay||VE|10.25|-67.59
Tamale||GH|9.40|-0.84
Heyuan||CN|23.73|114.68
Dĩ An|di an|VN|10.91|106.77
Kira||UG|0.40|32.63
Esna||EG|25.29|32.55
Joinville||BR|-26.30|-48.85
Huangshan||CN|29.71|118.31
Ḩamāh|hamah|SY|35.13|36.76
Jalgaon||IN|21.00|75.57
Kurnool||IN|15.83|78.04
Yola||NG|9.21|12.48
Rạch Giá|rach gia|VN|10.01|105.08
Amagasaki||JP|34.72|135.42
Manado||ID|1.48|124.85
Santo Domingo de los Colorados||EC|-0.25|-79.18
Ţarţūs|tartus|SY|34.89|35.89
Mek'ele|mekele|ET|13.50|39.48
Nazrēt|nazret|ET|8.55|39.27
Colorado Springs||US|38.83|-104.82
Niterói|niteroi|BR|-22.88|-43.10
Huancayo||PE|-12.07|-75.21
Al Hillah||IQ|32.46|44.42
Mbandaka||CD|0.05|18.26
Malanje||AO|-9.54|16.34
Namp’o|nampo|KP|38.74|125.41
Ciudad General Escobedo||MX|25.80|-100.32
Bacolod City||PH|10.67|122.95
Virginia Beach||US|36.85|-75.98
Wafangdian||CN|39.62|122.01
Mansilingan||PH|10.63|122.98
Kahama||TZ|-3.83|32.60
Hsinchu||TW|24.80|120.97
Katsushika||JP|35.73|139.85
Rāmgundam|ramgundam|IN|18.80|79.45
Batman||TR|37.89|41.13
Yongji||CN|34.87|110.44
Lishui||CN|28.46|119.91
Udaipur||IN|24.59|73.71
Warder||ET|6.97|45.34
Wenshan City||CN|23.36|104.25
Eslamshahr||IR|35.55|51.24
Juba||SS|4.85|31.58
Muratpaşa|muratpasa|TR|36.89|30.76
Bắc Giang|bac giang|VN|21.27|106.19
Şanlıurfa|sanliurfa|TR|37.17|38.79
Chengde||CN|40.95|117.96
Kursk||RU|51.73|36.18
Maheshtala||IN|22.51|88.25
Nam Định|nam dinh|VN|20.43|106.18
Constantine||DZ|36.37|6.61
Patiāla|patiala|IN|30.34|76.39
Boksburg||ZA|-26.21|28.26
Basuo||CN|19.10|108.67
Ensenada||MX|31.87|-116.60
Elazığ|elazig|TR|38.67|39.22
Jundiaí|jundiai|BR|-23.19|-46.88
Xochimilco||MX|19.25|-99.10
Shyamnagar||IN|22.83|88.37
Dasmariñas|dasmarinas|PH|14.33|120.94
Zhangjiajie||CN|29.13|110.48
Mataram||ID|-8.58|116.12
Korhogo||CI|9.46|-5.63
Fujisawa||JP|35.35|139.48
Bissau||GW|11.86|-15.60
Sandakan||MY|5.84|118.12
Mawlamyine||MM|16.49|97.63
Laval||CA|45.57|-73.69
Palma||ES|39.57|2.65
Sunch’ŏn|sunchon|KP|39.43|125.93
Sultangazi||TR|41.11|28.87
Uyo||NG|5.05|7.93
Bei’an|beian|CN|48.27|126.60
Davangere||IN|14.47|75.93
Ado-Ekiti||NG|7.62|5.22
Manizales||CO|5.07|-75.51
Masan||KR|35.13|126.83
Buôn Ma Thuột|buon ma thuot|VN|12.67|108.04
Ananindeua||BR|-1.37|-48.37
Stavropol||RU|45.03|41.96
Shuozhou||CN|39.32|112.42
Kashiwa||JP|35.86|139.98
Ogbomoso||NG|8.13|4.24
Tel Aviv||IL|32.08|34.78
Goma||CD|-1.67|29.23
Buenaventura||CO|3.58|-77.00
Welkom||ZA|-27.98|26.74
Sham Shui Po||HK|22.33|114.16
Machida||JP|35.54|139.45
Venustiano Carranza||MX|19.44|-99.10
Zagazig||EG|30.59|31.50
Vinnytsya||UA|49.23|28.47
Ismailia||EG|30.60|32.27
Ningde||CN|26.66|119.52
Akola||IN|20.71|77.00
Kima Kieza||AO|-8.83|13.30
Cusco||PE|-13.53|-71.97
Jiuquan||CN|39.74|98.52
Veracruz||MX|19.18|-96.14
East Jerusalem||PS|31.78|35.23
Bryansk||RU|53.27|34.32
Maltepe||TR|40.94|29.16
Sumgayit||AZ|40.59|49.67
Tando Bago||PK|24.79|68.97
Kuala Terengganu||MY|5.33|103.14
Toyota||JP|35.08|137.15
Matadi||CD|-5.84|13.46
Al Kharj||SA|24.16|47.33
Wong Tai Sin||HK|22.35|114.18
Minna||NG|9.62|6.55
Mandaluyong||PH|14.58|121.04
Xalapa de Enríquez|xalapa de enriquez|MX|19.53|-96.92
Rajpur Sonarpur||IN|22.44|88.43
Bratislava||SK|48.15|17.11
Taman Petaling||MY|3.20|101.65
Shinagawa||JP|33.64|133.01
Al Ḩasakah|al hasakah|SY|36.50|40.75
Luxor||EG|25.70|32.64
London||CA|42.98|-81.23
Awasa||ET|7.06|38.48
Chimoio||MZ|-19.12|33.48
Tando Allahyar||PK|25.46|68.72
Daloa||CI|6.88|-6.45
Dingxi||CN|35.57|104.62
Bamenda||CM|5.96|10.15
Tver||RU|56.86|35.90
Thái Nguyên|thai nguyen|VN|21.59|105.85
Boa Vista||BR|2.82|-60.67
Rio Branco||BR|-9.97|-67.81
Oakland||US|37.80|-122.27
Christchurch||NZ|-43.53|172.63
Korba||IN|22.35|82.70
Takamatsu||JP|34.33|134.05
Kowloon City||HK|22.33|114.19
Santos||BR|-23.96|-46.33
Tirana||AL|41.33|19.82
Mauá|maua|BR|-23.67|-46.46
San Juan||PR|18.47|-66.11
Alor Setar||MY|6.12|100.36
Tongchuan||CN|34.90|108.95
Pasay||PH|14.54|121.00
Nuevo Laredo||MX|27.48|-99.52
Toyama||JP|36.70|137.22
Tétouan|tetouan|MA|35.58|-5.37
Zürich|zurich|CH|47.37|8.55
Beylikdüzü|beylikduzu|TR|40.98|28.64
Việt Trì|viet tri|VN|21.32|105.40
Azcapotzalco||MX|19.49|-99.19
Tampa||US|27.95|-82.46
Montes Claros||BR|-16.73|-43.86
Bunamwaya||UG|0.25|32.56
Magnitogorsk||RU|53.40|59.01
Tulsa||US|36.15|-95.99
Jhānsi|jhansi|IN|25.46|78.58
Tseung Kwan O||HK|22.33|114.25
Ciudad Bolívar|ciudad bolivar|VE|8.12|-63.55
Kampung Kangkar Teberau||MY|1.53|103.75
Koumassi||CI|5.30|-3.97
San Nicolás de los Garza|san nicolas de los garza|MX|25.74|-100.30
Guyuan||CN|36.01|106.28
Wandsbek||DE|53.58|10.08
Minneapolis||US|44.98|-93.26
Jayapura||ID|-2.53|140.72
Thoothukudi||IN|8.77|78.13
Ardabīl|ardabil|IR|38.25|48.29
Ballari||IN|15.14|76.92
Chaoyang||CN|41.57|120.46
Gaza||PS|31.50|34.47
Maringá|maringa|BR|-23.43|-51.94
Yokosuka||JP|35.28|139.67
Kom Ombo||EG|24.48|32.95
Saltivka||UA|50.02|36.35
Nagasaki||JP|32.75|129.88
Gujangbagh||CN|37.11|79.93
Tonalá|tonala|MX|20.62|-103.24
Panama City||PA|8.99|-79.52
Piracicaba||BR|-22.73|-47.65
Uvira||CD|-3.40|29.14
Hirakata||JP|34.81|135.65
Ivanovo||RU|57.00|40.97
Cumaná|cumana|VE|10.46|-64.18
Newcastle||ZA|-27.76|29.93
Gumi||KR|36.11|128.34
Jixi||CN|45.29|130.96
Kuching||MY|1.55|110.33
Gifu||JP|35.42|136.76
Caruaru||BR|-8.28|-35.98
Tongling||CN|30.95|117.78
Tarlac City||PH|15.48|120.60
Toyonaka||JP|34.78|135.47
Kassala||SD|15.45|36.40
Miyazaki||JP|31.92|131.42
Lekki||NG|6.45|3.48
Antofagasta||CL|-23.65|-70.40
Wah Cantt||PK|33.77|72.75
Bhāgalpur|bhagalpur|IN|25.24|86.97
Agartala||IN|23.84|91.28
Dayrah||AE|25.27|55.30
West Jerusalem||IL|31.78|35.22
Bida||NG|9.08|6.01
Bunia||CD|1.56|30.25
Antakya||TR|36.21|36.16
Quận Mười|quan muoi|VN|10.77|106.67
Sunshine Coast||AU|-26.66|153.08
Kisumu||KE|-0.10|34.76
Luhansk||UA|48.57|39.31
"""

private const val CITIES_2: String = """
Bengkulu||ID|-3.80|102.27
Barinas||VE|8.62|-70.23
Wichita||US|37.69|-97.34
Al Hoceïma|al hoceima|MA|35.25|-3.94
Szczecin||PL|53.43|14.55
Delmas||HT|18.54|-72.30
Vila Velha||BR|-20.33|-40.29
Bologna||IT|44.49|11.34
Sejong||KR|36.59|127.29
Cazenga||AO|-8.84|13.28
Samsun||TR|41.28|36.34
Tallinn||EE|59.44|24.75
El Obeid||SD|13.18|30.22
Santa Fe||AR|-31.65|-60.71
San-Pédro|san-pedro|CI|4.75|-6.64
Takoradi||GH|4.90|-1.76
Samut Prakan||TH|13.60|100.60
Ambato||EC|-1.25|-78.62
Windhoek||NA|-22.56|17.08
Abomey-Calavi||BJ|6.45|2.36
Sector 3||RO|44.42|26.17
Bawshar||OM|23.58|58.40
Wellington||NZ|-41.29|174.78
Brno||CZ|49.20|16.61
Iaşi|iasi|RO|47.17|27.60
Pétionville|petionville|HT|18.51|-72.29
Utrecht||NL|52.09|5.12
Bafoussam||CM|5.48|10.42
Chitungwiza||ZW|-18.01|31.08
Bharatpur||NP|27.68|84.44
Sector 6||RO|44.44|26.02
Canberra||AU|-35.28|149.13
Avellaneda||AR|-34.66|-58.37
Florence||IT|43.78|11.25
Al Qadarif||SD|14.03|35.38
Hrodna||BY|53.68|23.83
Malmö|malmo|SE|55.61|13.00
Manukau City||NZ|-36.99|174.88
Maradi||NE|13.50|7.10
Maseru||LS|-29.32|27.48
Vitebsk||BY|55.19|30.20
Taraz||KZ|42.90|71.37
Tete||MZ|-16.16|33.59
Misratah||LY|32.38|15.09
Kyzylorda||KZ|44.85|65.51
Mahilyow||BY|53.91|30.34
Yunusobod||UZ|41.37|69.28
Ras Al Khaimah||AE|25.79|55.94
Bahir Dar||ET|11.59|37.39
Quelimane||MZ|-17.88|36.89
Sikasso||ML|11.32|-5.67
Bimbo||CF|4.26|18.42
Kalemyo||MM|23.19|94.06
Camagüey|camaguey|CU|21.38|-77.92
Brest||BY|52.11|23.72
Hŭngnam|hungnam|KP|39.84|127.63
Toamasina||MG|-18.15|49.40
Doha||QA|25.29|51.53
Annaba||DZ|36.90|7.77
Nice||FR|43.70|7.27
Serekunda||GM|13.44|-16.68
Kaesŏng|kaesong|KP|37.97|126.55
Lublin||PL|51.25|22.57
San José|san jose|CR|9.93|-84.08
Viña del Mar|vina del mar|CL|-33.02|-71.55
Nukus||UZ|42.46|59.61
Blida||DZ|36.47|2.83
Ganja||AZ|40.68|46.36
Oral||KZ|51.25|51.43
Soyapango||SV|13.71|-89.14
Guédiawaye|guediawaye|SN|14.77|-17.40
Plovdiv||BG|42.15|24.75
Wŏnsan|wonsan|KP|39.15|127.44
Chipata||ZM|-13.63|32.65
Chongjin||KP|41.80|129.78
Nantes||FR|47.22|-1.55
Espoo||FI|60.21|24.65
Kikuyu||KE|-1.25|36.66
Osh||KG|40.53|72.80
Portoviejo||EC|-1.06|-80.45
San Miguelito||PA|9.05|-79.47
Holguín|holguin|CU|20.89|-76.26
Zinder||NE|13.81|8.99
Varna||BG|43.22|27.91
Marne La Vallée|marne la vallee|FR|48.84|2.64
Constanţa|constanta|RO|44.18|28.63
New Delhi||IN|28.62|77.21
Thessaloníki|thessaloniki|GR|40.64|22.93
Thiès|thies|SN|14.79|-16.93
Eloy Alfaro||EC|-2.17|-79.84
Maroua||CM|10.59|14.32
Port-de-Paix||HT|19.94|-72.83
Graz||AT|47.07|15.44
Ciudad del Este||PY|-25.50|-54.65
Solwezi||ZM|-12.17|26.39
South Dublin||IE|53.29|-6.34
Winejok||SS|9.01|27.57
Pātan|patan|NP|27.68|85.31
Fergana||UZ|40.38|71.78
Kaolack||SN|14.15|-16.07
Rufisque||SN|14.72|-17.27
Bergen||NO|60.39|5.32
Sector 2||RO|44.45|26.13
Batna||DZ|35.56|6.17
Kaunas||LT|54.90|23.91
Machala||EC|-3.26|-79.96
Kabwe||ZM|-14.45|28.45
Sector 4||RO|44.38|26.12
Cluj-Napoca||RO|46.77|23.60
Sekondi||GH|4.93|-1.71
Kyengera||UG|0.30|32.50
Haifa||IL|32.81|35.00
Århus|arhus|DK|56.16|10.21
Mbour||SN|14.42|-16.96
Port Moresby||PG|-9.48|147.15
Valparaíso|valparaiso|CL|-33.04|-71.63
Lichinga||MZ|-13.31|35.24
Sfax||TN|34.74|10.76
Bukhara||UZ|39.77|64.43
Ostrava||CZ|49.83|18.28
Gagnoa||CI|6.13|-5.95
Ulu Bedok||SG|1.33|103.93
Bedok New Town||SG|1.33|103.94
Yamoussoukro||CI|6.82|-5.28
Bab Ezzouar||DZ|36.73|3.18
Strasbourg||FR|48.58|7.75
Isfara||TJ|40.13|70.63
Istaravshan||TJ|39.91|69.00
Guantánamo|guantanamo|CU|20.14|-75.21
Ar Rayyān|ar rayyan|QA|25.29|51.42
Ljubljana||SI|46.05|14.51
Jalālābād|jalalabad|AF|34.43|70.45
Birgañj|birganj|NP|27.02|84.88
Russeifa||JO|32.02|36.05
Sengkang New Town||SG|1.39|103.89
Saint-Marc||HT|19.11|-72.70
Djelfa||DZ|34.67|3.26
Tampines Estate||SG|1.36|103.94
Gent||BE|51.05|3.72
Porto-Novo||BJ|6.50|2.60
Bégoua|begoua|CF|4.45|18.53
Jurong Town||SG|1.33|103.72
Antsirabe||MG|-19.87|47.03
Yei||SS|4.09|30.68
Tampere||FI|61.50|23.79
Mahajanga||MG|-15.72|46.32
Tampines New Town||SG|1.35|103.95
North Shore||NZ|-36.80|174.75
Rishon LeTsiyyon||IL|31.97|34.79
Chingola||ZM|-12.53|27.88
Ñuñoa|nunoa|CL|-33.45|-70.58
Parakou||BJ|9.34|2.63
Kenema||SL|7.88|-11.19
Woodlands||SG|1.44|103.79
Mueang Nonthaburi||TH|13.86|100.51
Petaẖ Tiqva|petah tiqva|IL|32.09|34.89
Godomè|godome|BJ|6.39|2.35
Vantaa||FI|60.29|25.04
Porto||PT|41.15|-8.61
Ḩayy Khildā|hayy khilda|JO|31.99|35.84
Santa Clara||CU|22.41|-79.97
Niš|nis|RS|43.32|21.90
San Bernardo||CL|-33.59|-70.70
Mzuzu||MW|-11.47|34.02
Insein||MM|16.89|96.10
San Miguel||SV|13.48|-88.18
Gaborone||BW|-24.65|25.91
Groningen||NL|53.22|6.57
Biratnagar||NP|26.46|87.27
Bago||MM|17.34|96.48
Musaffah||AE|24.36|54.48
Berbera||SO|10.44|45.01
Almendares||CU|23.11|-82.42
Ngaoundéré|ngaoundere|CM|7.33|13.58
Podgorica||ME|42.44|19.26
Eindhoven||NL|51.44|5.48
Georgetown||GY|6.80|-58.16
Kismayo||SO|-0.36|42.55
Danlí|danli|HN|14.03|-86.58
Bo||SL|7.96|-11.74
Türkmenabat|turkmenabat|TM|39.07|63.58
Marka||SO|1.72|44.77
Tripoli||LB|34.43|35.84
Croix-des-Bouquets||HT|18.58|-72.23
Netanya||IL|32.33|34.86
Nassau||BS|25.06|-77.34
San Lorenzo||PY|-25.34|-57.51
Diez de Octubre||CU|23.09|-82.36
Ashdod||IL|31.79|34.65
Nzérékoré|nzerekore|GN|7.76|-8.82
Kumba||CM|4.64|9.45
Košice|kosice|SK|48.71|21.26
Sucre||BO|-19.03|-65.26
Mutare||ZW|-18.97|32.67
Cork||IE|51.90|-8.47
Paramaribo||SR|5.87|-55.17
La Ceiba||HN|15.76|-86.78
Tilburg||NL|51.56|5.09
Sousse||TN|35.83|10.64
Kankan||GN|10.39|-9.31
Mbarara||UG|-0.60|30.65
Banja Luka||BA|44.78|17.21
Dehiwala-Mount Lavinia||LK|6.84|79.87
Chon Buri||TH|13.36|100.98
Koutiala||ML|12.39|-5.47
San Pedro de Macorís|san pedro de macoris|DO|18.45|-69.31
Trondheim||NO|63.43|10.40
Oulu||FI|65.01|25.47
La Ceiba||HN|15.77|-86.83
Novi Sad||RS|45.25|19.84
Kŭlob|kulob|TJ|37.91|69.78
Cape Coast||GH|5.11|-1.25
Cobán|coban|GT|15.47|-90.37
Konibodom||TJ|40.29|70.43
Burgas||BG|42.51|27.47
Oruro||BO|-17.97|-67.09
La Romana||DO|18.42|-68.97
Kasangati||UG|0.44|32.60
Turku||FI|60.45|22.27
Epworth||ZW|-17.89|31.15
Ségou|segou|ML|13.44|-6.26
Bobruysk||BY|53.15|29.21
Linz||AT|48.31|14.29
Dhangaḍhi̇̄|dhangadhi|NP|28.70|80.59
Zliten||LY|32.47|14.57
Bayamón|bayamon|PR|18.40|-66.16
Fianarantsoa||MG|-21.45|47.09
Atsiaman||GH|5.70|-0.33
Debrecen||HU|47.53|21.62
Al Khums||LY|32.65|14.26
Favoriten||AT|48.16|16.38
Geneva||CH|46.20|6.15
Daşoguz|dasoguz|TM|41.84|59.97
Nicosia||CY|35.17|33.35
Charleroi||BE|50.41|4.44
Az Zāwīyah|az zawiyah|LY|32.76|12.73
El Dibir||SO|11.77|51.22
Lusail||QA|25.42|51.51
Capiatá|capiata|PY|-25.36|-57.45
Laayoune||EH|27.14|-13.19
Khirdalan||AZ|40.45|49.76
Phra Pradaeng||TH|13.66|100.53
Moundou||TD|8.57|16.08
Hetauda||NP|27.43|85.03
Durrës|durres|AL|41.32|19.45
Maharagama||LK|6.85|79.93
Liège|liege|BE|50.63|5.57
Kayes||ML|14.45|-11.44
Manéah|maneah|GN|9.73|-13.42
Braga||PT|41.55|-8.42
Luanshya||ZM|-13.14|28.42
Bang Khae||TH|13.69|100.41
Hamilton||NZ|-37.78|175.28
Hat Yai||TH|7.01|100.48
Mukono||UG|0.35|32.76
Khujand||TJ|40.28|69.62
Ashaiman||GH|5.70|-0.03
Pak Kret||TH|13.91|100.50
Donaustadt||AT|48.23|16.46
Batumi||GE|41.64|41.63
Mopti||ML|14.48|-4.18
Khuraybat as Sūq|khuraybat as suq|JO|31.88|35.92
Zawiya||LY|32.75|12.73
Breda||NL|51.59|4.78
Dubréka|dubreka|GN|9.79|-13.52
Dessalines||HT|19.26|-72.52
Wādī as Sīr|wadi as sir|JO|31.95|35.82
Odense||DK|55.40|10.39
Sacaba||BO|-17.40|-66.04
Quetzaltenango||GT|14.84|-91.52
Amadora||PT|38.75|-9.23
Toliara||MG|-23.35|43.67
Basel||CH|47.56|7.57
Uppsala||SE|59.86|17.64
Santa Ana||SV|13.99|-89.56
Al Muharraq||BH|26.26|50.61
Bella Vista||DO|18.46|-69.95
Khān Yūnis|khan yunis|PS|31.34|34.31
Bata||GQ|1.86|9.77
Quillacollo||BO|-17.39|-66.28
Gisenyi||RW|-1.70|29.26
Klaipėda|klaipeda|LT|55.71|21.14
Prizren||XK|42.21|20.74
East Helsinki||FI|60.21|25.08
Carolina||PR|18.38|-65.96
Baranovichi||BY|53.13|26.01
Jaffna||LK|9.67|80.01
Pilsen||CZ|49.75|13.38
Jabālyā|jabalya|PS|31.53|34.48
Moratuwa||LK|6.77|79.88
Pátra|patra|GR|38.25|21.74
Mary||TM|37.59|61.83
Linköping|linkoping|SE|58.41|15.62
Zenica||BA|44.20|17.90
Ḩawallī|hawalli|KW|29.33|48.03
Port-Gentil||GA|-0.72|8.78
Piraeus||GR|37.94|23.65
Sidon||LB|33.56|35.37
‘Ibrī|ibri|OM|23.23|56.52
Şalālah|salalah|OM|17.02|54.09
Floridsdorf||AT|48.25|16.40
Nkongsamba||CM|4.95|9.94
Kunduz||AF|36.73|68.86
Kindia||GN|10.06|-12.87
Tauranga||NZ|-37.69|176.17
Szeged||HU|46.25|20.15
Malakal||SS|9.53|31.66
Anderlecht||BE|50.84|4.31
Hebron||PS|31.53|35.09
Mejicanos||SV|13.72|-89.19
Koudougou||BF|12.25|-2.37
Dhamār|dhamar|YE|14.54|44.41
Sukrah||TN|36.88|10.25
Jalapa||GT|14.64|-89.99
Tahoua||NE|14.89|5.27
Tarija||BO|-21.54|-64.73
Gweru||ZW|-19.45|29.82
Salzburg||AT|47.80|13.04
Tiraspol||MD|46.84|29.63
Escuintla||GT|14.30|-90.79
Örebro|orebro|SE|59.27|15.21
Malabo||GQ|3.76|8.78
Ar Ramthā|ar ramtha|JO|32.56|36.01
Zemun||RS|44.85|20.40
Villa Canales||GT|14.48|-90.53
Port Louis||MU|-20.16|57.50
Saint-Denis||RE|-20.88|55.45
Miskolc||HU|48.10|20.78
Janzūr|janzur|LY|32.82|13.02
San Cristóbal|san cristobal|DO|18.42|-70.11
Limassol||CY|34.68|33.04
Musanze||RW|-1.50|29.63
Stavanger||NO|58.97|5.73
Malatia-Sebastia||AM|40.17|44.45
Dili||TL|-8.56|125.57
Split||HR|43.51|16.44
Agadez||NE|16.97|7.99
Jyväskylä|jyvaskyla|FI|62.24|25.72
Ruqi||SO|9.97|43.43
Kalaban Koro||ML|12.57|-8.03
Siguiri||GN|11.42|-9.17
As Sālimīyah|as salimiyah|KW|29.33|48.08
Kragujevac||RS|44.02|20.92
Manama||BH|26.23|50.59
Lárisa|larisa|GR|39.63|22.42
Nouadhibou||MR|20.94|-17.04
Pécs|pecs|HU|46.08|18.23
Spanish Town||JM|17.99|-76.96
León|leon|NI|12.44|-86.88
Aalborg||DK|57.05|9.92
Tuzla||BA|44.54|18.67
Puerto Cortez||HN|15.83|-87.93
Ghazni||AF|33.55|68.42
Coimbra||PT|40.21|-8.42
Shengavit||AM|40.16|44.48
Catacamas||HN|14.85|-85.89
Şaḩam|saham|OM|24.17|56.89
Abéché|abeche|TD|13.83|20.83
Peristéri|peristeri|GR|38.02|23.69
Sollentuna||SE|59.43|17.95
Siem Reap||KH|13.36|103.86
Şabāḩ as Sālim|sabah as salim|KW|29.26|48.06
Lausanne||CH|46.52|6.63
Choloma||HN|15.61|-87.95
Kairouan||TN|35.68|10.10
Budapest XI. kerület|budapest xi. kerulet|HU|47.48|19.04
Sarh||TD|9.15|18.38
Bizerte||TN|37.27|9.87
Praia||CV|14.93|-23.51
Ponce||PR|18.01|-66.62
Nor Nork||AM|40.20|44.57
Negombo||LK|7.21|79.84
Irákleion|irakleion|GR|35.33|25.14
Antsiranana||MG|-12.32|49.29
Saaba||BF|12.37|-1.41
Tyre||LB|33.27|35.19
Kutaisi||GE|42.27|42.69
Madīnat Ḩamad|madinat hamad|BH|26.12|50.51
Gao||ML|16.27|-0.04
Kentron||AM|40.18|44.51
Franceville||GA|-1.63|13.58
Dunedin||NZ|-45.87|170.50
Schaerbeek||BE|50.87|4.38
Innsbruck||AT|47.26|11.39
Nablus||PS|32.22|35.25
Umeå|umea|SE|63.83|20.26
Masaya||NI|11.97|-86.10
Aley||LB|33.81|35.60
Erebuni||AM|40.13|44.53
Carnot||CF|4.94|15.88
Leiria||PT|39.74|-8.81
Rustavi||GE|41.56|44.98
Koidu||SL|8.64|-10.97
Yevlakh||AZ|40.62|47.15
Wau||SS|7.70|27.99
Chinandega||NI|12.63|-87.13
Lambaré|lambare|PY|-25.35|-57.61
Rafaḩ|rafah|PS|31.30|34.24
Savannakhet||LA|16.57|104.76
Sakiet ed Daier||TN|34.79|10.81
Willemstad||CW|12.12|-68.89
Bălţi|balti|MD|47.76|27.93
Santa Tecla||SV|13.68|-89.28
Ouahigouya||BF|13.58|-2.42
Manas||KG|40.94|72.99
Ajapnyak||AM|40.20|44.47
Kaya||BF|13.09|-1.08
Bern||CH|46.95|7.45
Stara Zagora||BG|42.43|25.64
Ruse||BG|43.85|25.95
Dolisie||CG|-4.20|12.67
El Mourouj||TN|36.71|10.21
Fernando de la Mora||PY|-25.34|-57.52
Nabatîyé et Tahta|nabatiye et tahta|LB|33.38|35.48
Rustaq||OM|23.39|57.42
Kwekwe||ZW|-18.93|29.81
Arabkir||AM|40.21|44.50
Battambang||KH|13.10|103.20
Reykjavík|reykjavik|IS|64.14|-21.90
Brugge||BE|51.21|3.22
Zomba||MW|-15.39|35.32
Pita Kotte||LK|6.89|79.90
Setúbal|setubal|PT|38.52|-8.89
Abomey||BJ|7.18|1.99
Sokodé|sokode|TG|8.98|1.13
Banfora||BF|10.64|-4.75
Kadoma||ZW|-18.33|29.92
Kristiansand||NO|58.15|8.00
Čačak|cacak|RS|43.89|20.35
Sri Jayewardenepura Kotte||LK|6.88|79.91
Ar Rifā‘|ar rifa|BH|26.13|50.55
Vacoas||MU|-20.30|57.48
Vlorë|vlore|AL|40.47|19.48
Lasnamäe|lasnamae|EE|59.43|24.86
Balkh||AF|36.76|66.90
Salto||UY|-31.39|-57.96
Petržalka|petrzalka|SK|48.12|17.13
Apopa||SV|13.81|-89.18
Taipa||MO|22.16|113.56
Winterthur||CH|47.51|8.72
Beau Bassin-Rose Hill||MU|-20.23|57.47
Bokhtar||TJ|37.84|68.78
Manzini||SZ|-26.50|31.38
Bender||MD|46.83|29.48
Matagalpa||NI|12.93|-85.92
Sohar||OM|24.35|56.71
Rijeka||HR|45.33|14.44
Mitrovicë|mitrovice|XK|42.88|20.87
Arlit||NE|18.74|7.39
Dakhla||EH|23.68|-15.96
Mingachevir||AZ|40.76|47.06
Drammen||NO|59.74|10.20
Funchal||PT|32.67|-16.93
Saint-Paul||RE|-21.01|55.27
Mostar||BA|43.34|17.81
Kara||TG|9.55|1.19
Berbérati|berberati|CF|4.26|15.79
Male||MV|4.18|73.51
Francistown||BW|-21.17|27.51
Nkayi||CG|-4.18|13.29
Liberec||CZ|50.77|15.06
Portmore||JM|17.97|-76.89
Limerick||IE|52.66|-8.62
Maldonado||UY|-34.90|-54.95
Elbasan||AL|41.11|20.08
Kallithéa|kallithea|GR|37.95|23.70
Juan Díaz|juan diaz|PA|9.04|-79.44
Subotica||RS|46.10|19.67
Nyagatare||RW|-1.30|30.32
Olomouc||CZ|49.60|17.25
Šiauliai|siauliai|LT|55.93|23.32
Paoy Paet||KH|13.66|102.56
Thimphu||BT|27.47|89.64
Bridgetown||BB|13.11|-59.62
Habboûch|habbouch|LB|33.41|35.48
Erdenet||MN|49.03|104.08
Brikama||GM|13.27|-16.65
Naxçıvan|naxcivan|AZ|39.21|45.41
Pouytenga||BF|12.25|-0.43
Estelí|esteli|NI|13.09|-86.36
Maribor||SI|46.56|15.65
Limpio||PY|-25.17|-57.49
Shkodër|shkoder|AL|42.07|19.51
Owendo||GA|0.29|9.50
Frederiksberg||DK|55.68|12.53
Djougou||BJ|9.71|1.67
Leskovac||RS|43.00|21.95
Nemby||PY|-25.39|-57.54
Gjakovë|gjakove|XK|42.38|20.43
Bohicon||BJ|7.18|2.07
České Budějovice|ceske budejovice|CZ|48.97|14.47
Nouméa|noumea|NC|-22.27|166.45
Nasinu||FJ|-18.07|178.51
Türkmenbaşy|turkmenbasy|TM|40.02|52.96
Tartu||EE|58.38|26.73
Thakhèk|thakhek|LA|17.41|104.83
‘Amrān|amran|YE|15.66|43.94
Hradec Králové|hradec kralove|CZ|50.21|15.83
Pleven||BG|43.42|24.62
Fort-de-France||MQ|14.60|-61.07
Lillestrøm|lillestrom|NO|59.96|11.05
Granada||NI|11.93|-85.95
Lankaran||AZ|38.75|48.85
Sambava||MG|-14.27|50.17
Alaghsas||NE|17.02|8.02
Mogoditshane||BW|-24.63|25.87
Balkanabat||TM|39.51|54.37
Arecibo||PR|18.47|-66.72
Gitarama||RW|-2.07|29.76
Caguas||PR|18.23|-66.05
Al Farwānīyah|al farwaniyah|KW|29.28|47.96
Nitra||SK|48.31|18.08
Gbarnga||LR|7.00|-9.47
Galway||IE|53.27|-9.05
Panevėžys|panevezys|LT|55.73|24.36
Birni N Konni||NE|13.80|5.25
Sandnes||NO|58.85|5.74
Maun||BW|-19.98|23.42
Makeni||SL|8.89|-12.04
Rivera||UY|-30.91|-55.55
Karakol||KG|42.49|78.39
Saint-Pierre||RE|-21.34|55.48
Darhan||MN|49.49|105.92
Sliven||BG|42.69|26.33
Bambari||CF|5.77|20.68
Prešov|presov|SK|49.00|21.24
David||PA|8.43|-82.43
Montego Bay||JM|18.47|-77.92
Muhanga||RW|-2.02|29.71
Kelo||TD|9.31|15.81
Le Tampon||RE|-21.28|55.52
Luzern||CH|47.05|8.31
Paysandú|paysandu|UY|-32.32|-58.08
Guaynabo||PR|18.36|-66.11
Žilina|zilina|SK|49.22|18.74
Tallaght||IE|53.29|-6.37
Atakpamé|atakpame|TG|7.53|1.13
Curepipe||MU|-20.32|57.53
Daugavpils||LV|55.88|26.53
Colón|colon|PA|9.36|-79.90
Kuacjok||SS|8.30|27.98
Pakse||LA|15.12|105.80
Suva||FJ|-18.14|178.43
Quatre Bornes||MU|-20.26|57.48
Arraiján|arraijan|PA|8.94|-79.64
Al Maţār al ‘Atīq|al matar al atiq|QA|25.25|51.56
Luxembourg||LU|49.61|6.13
Dangkao||KH|11.51|104.89
Lae||PG|-6.72|147.00
Mbabane||SZ|-26.32|31.13
Buchanan||LR|5.88|-10.05
Sankt Gallen||CH|47.42|9.37
Bihać|bihac|BA|44.82|15.87
Osijek||HR|45.55|18.69
Kampong Chhnang||KH|12.25|104.67
Trujillo Alto||PR|18.35|-66.01
Rundu||NA|-17.92|19.77
Kpalimé|kpalime|TG|6.90|0.63
Kumanovo||MK|42.13|21.72
Molepolole||BW|-24.41|25.50
Keren||ER|15.78|38.45
Moroni||KM|-11.70|43.26
Am Timan||TD|11.04|20.28
Banská Bystrica|banska bystrica|SK|48.74|19.15
Prilep||MK|41.35|21.55
Walvis Bay||NA|-22.96|14.51
Sihanoukville||KH|10.61|103.53
Oyem||GA|1.60|11.58
Sitrah||BH|26.15|50.62
Suva Reka||XK|42.36|20.82
Larnaca||CY|34.92|33.63
Esbjerg||DK|55.47|8.45
Bouar||CF|5.93|15.60
Delgado||SV|13.72|-89.17
Tokmok||KG|42.84|75.30
Ilidža|ilidza|BA|43.83|18.31
Moanda||GA|-1.57|13.20
Doba||TD|8.66|16.85
Pala||TD|9.36|14.91
Bayramaly||TM|37.62|62.17
Dainava (Kaunas)||LT|54.92|23.97
Las Piedras||UY|-34.73|-56.22
Karonga||MW|-9.93|33.93
Bitola||MK|41.03|21.34
Las Cumbres||PA|9.09|-79.54
Mindelo||CV|16.89|-24.98
Al Faḩāḩīl|al fahahil|KW|29.08|48.13
Mustamäe|mustamae|EE|59.40|24.68
Stróvolos|strovolos|CY|35.15|33.33
Kesklinn||EE|59.44|24.76
Tejen||TM|37.38|60.51
Chaguanas||TT|10.52|-61.42
Liepāja|liepaja|LV|56.50|21.01
Zadar||HR|44.12|15.23
Jidd Ḩafş|jidd hafs|BH|26.22|50.55
Bununka Kunda||GM|13.43|-16.69
Kasungu||MW|-13.03|33.48
Al Manşūrah|al mansurah|QA|25.27|51.53
Dār Kulayb|dar kulayb|BH|26.07|50.50
Sokhumi||GE|43.01|40.99
Ban Khoan||LA|20.35|100.09
Bairro Militar||GW|11.87|-15.62
Belize City||BZ|17.50|-88.20
Gitega||BI|-3.43|29.92
Čair|cair|MK|42.02|21.44
Bandar Seri Begawan||BN|4.89|114.94
Ganta||LR|7.24|-8.98
Põhja-Tallinn|pohja-tallinn|EE|59.45|24.70
Tetovo||MK|42.01|20.97
Lushnjë|lushnje|AL|40.94|19.70
Limón|limon|CR|9.99|-83.04
Butare||RW|-2.60|29.74
Trnava||SK|48.38|17.59
Randers||DK|56.46|10.04
Ntoum||GA|0.39|9.76
Berat||AL|40.71|19.95
Kiffa||MR|16.62|-11.40
Maputsoe||LS|-28.89|27.90
Bassar||TG|9.25|0.78
Ngozi||BI|-2.91|29.83
Kolding||DK|55.49|9.47
Cayenne||GF|4.94|-52.33
Mateare||NI|12.24|-86.43
La Chorrera||PA|8.88|-79.78
Dar Naim||MR|18.11|-15.93
Fier-Çifçi|fier-cifci|AL|40.72|19.57
Tacuarembó|tacuarembo|UY|-31.72|-55.98
Mangochi||MW|-14.48|35.26
Waterford||IE|52.26|-7.11
Kuwait City||KW|29.37|47.97
Néma|nema|MR|16.62|-7.26
Dayr al Balaḩ|dayr al balah|PS|31.42|34.35
Ferizaj||XK|42.37|21.16
Mbera||MR|15.86|-5.79
Mpanda||BI|-3.17|29.40
Kayes||CG|-4.20|13.29
Glogovac||XK|42.63|20.89
Kisela Voda||MK|41.95|21.50
Nikšić|niksic|ME|42.77|18.94
Ar Rumaythīyah|ar rumaythiyah|KW|29.31|48.07
Dapaong||TG|10.86|0.21
Veles||MK|41.72|21.77
Ksar||MR|18.10|-15.96
Saint-André|saint-andre|RE|-20.96|55.65
Xam Nua||LA|20.42|104.05
Sukuta||GM|13.41|-16.71
Mon Repos||TT|10.28|-61.45
Honiara||SB|-9.43|159.95
Kaédi|kaedi|MR|16.15|-13.51
Melo||UY|-32.37|-54.16
San Francisco||CR|9.99|-84.13
Tsévié|tsevie|TG|6.43|1.21
Serowe||BW|-22.39|26.71
Rumonge||BI|-3.97|29.44
Tlokweng||BW|-24.67|25.97
Rîbniţa|ribnita|MD|47.77|29.01
San Fernando||TT|10.28|-61.47
Bossangoa||CF|6.49|17.46
Sesvete||HR|45.83|16.12
Luang Prabang||LA|19.89|102.15
Waterloo||SL|8.34|-13.07
Jelgava||LV|56.65|23.71
Mamoudzou||YT|-12.78|45.23
Narva||EE|59.38|28.19
Az̧ Z̧a‘āyin|az zaayin|QA|25.58|51.48
Saint-Louis||RE|-21.29|55.41
Les Abymes||GP|16.27|-61.51
São Tomé|sao tome|ST|0.34|6.73
Swakopmund||NA|-22.68|14.53
Palapye||BW|-22.55|27.13
Lautoka||FJ|-17.62|177.45
Kakata||LR|6.53|-10.35
Pula||HR|44.87|13.85
Sé|se|MO|22.19|113.55
Jūrmala|jurmala|LV|56.97|23.77
Gjilan||XK|42.46|21.47
Saint John’s|saint johns|AG|17.12|-61.84
Haabersti||EE|59.42|24.65
Saint Croix||VI|17.73|-64.75
Ali Sabih||DJ|11.16|42.71
Uzgen||KG|40.77|73.30
Gabú|gabu|GW|12.28|-14.22
Qayroqqum||TJ|40.27|69.80
Alytus||LT|54.40|24.04
Port of Spain||TT|10.67|-61.52
Pajok||SS|3.87|32.48
Impfondo||CG|1.62|18.06
Talinding||GM|13.43|-16.67
Kara-Balta||KG|42.81|73.85
Saipan||MP|15.21|145.75
Kibuye||RW|-2.06|29.35
Alajuela||CR|10.02|-84.21
Mandeville||JM|18.04|-77.51
Lambaréné|lambarene|GA|-0.70|10.24
Mohale's Hoek|mohales hoek|LS|-30.15|27.48
Lucaya||BS|26.53|-78.67
Himora||ER|14.30|36.61
Faji Kunda||GM|13.42|-16.67
Contumo||GW|11.85|-15.62
Liberia||CR|10.64|-85.44
Mafeteng||LS|-29.82|27.24
Slavonski Brod||HR|45.16|18.02
Dededo Village||GU|13.52|144.84
Port Loko||SL|8.77|-12.79
Choibalsan||MN|48.07|114.53
May Pen||JM|17.96|-77.25
Reino de Bandim||GW|11.85|-15.60
Linden||GY|6.01|-58.31
Gogrial||SS|8.53|28.10
Lukavac||BA|44.54|18.53
Madīnat Khalīfah|madinat khalifah|QA|25.32|51.48
Drogheda||IE|53.72|-6.35
Hlotse||LS|-28.87|28.05
An Najmah||QA|25.27|51.54
Oshakati||NA|-17.79|15.70
Bakau||GM|13.48|-16.68
Balykchy||KG|42.46|76.19
Boujdour||EH|26.13|-14.49
Famagusta||CY|35.12|33.94
Nadi||FJ|-17.80|177.42
Gori||GE|41.99|44.11
Salima||MW|-13.78|34.46
Poti||GE|42.14|41.67
Sengkurong||BN|4.88|114.83
Ouesso||CG|1.61|16.05
Šilainiai|silainiai|LT|54.93|23.89
Butha-Buthe||LS|-28.77|28.25
Le Lamentin||MQ|14.61|-61.00
Apia||WS|-13.83|-171.77
Tarawa||KI|1.33|172.98
Arawa||PG|-6.23|155.57
Zugdidi||GE|42.51|41.87
Kópavogur|kopavogur|IS|64.11|-21.91
Káto Lakatámeia|kato lakatameia|CY|35.12|33.33
Njala||SL|8.23|-12.02
Paraíso|paraiso|CR|9.84|-83.87
Nalayh||MN|47.77|107.28
Mörön|moron|MN|49.63|100.16
Mentiri||BN|4.97|115.02
Missira||GW|11.86|-15.61
Saint-Joseph||RE|-21.38|55.62
Zwedru||LR|6.07|-8.14
Harbel||LR|6.25|-10.36
Madīnat ‘Īsá|madinat isa|BH|26.17|50.55
Celje||SI|46.23|15.26
Mabote||LS|-29.28|27.52
Kranj||SI|46.24|14.36
Muang Phônsavan|muang phonsavan|LA|19.45|103.19
Banjul||GM|13.45|-16.58
Saint-Benoît|saint-benoit|RE|-21.04|55.72
Cibitoke||BI|-2.89|29.12
Esch-sur-Alzette||LU|49.50|5.98
Luhuan||MO|22.12|113.55
Paphos||CY|34.78|32.42
Port-Vila||VU|-17.74|168.31
Owando||CG|-0.48|15.90
Puntarenas||CR|9.98|-84.84
Rio Claro||TT|10.31|-61.18
Harper||LR|4.38|-7.71
New Amsterdam||GY|6.25|-57.52
Arima||TT|10.64|-61.28
San Isidro||CR|9.37|-83.70
Cahul||MD|45.90|28.20
Ungheni||MD|47.21|27.80
Rehoboth||NA|-23.32|17.09
Quthing||LS|-30.40|27.70
Kayanza||BI|-2.92|29.63
Mount Hagen||PG|-5.86|144.23
Katima Mulilo||NA|-17.50|24.28
Bafatá|bafata|GW|12.17|-14.66
Otjiwarongo||NA|-20.46|16.65
Monaco||MC|43.74|7.42
Dikhil||DJ|11.10|42.37
Ventspils||LV|57.39|21.56
Panatina||SB|-9.43|160.01
Cendajuru||BI|-3.29|30.60
San Pawl il-Baħar||MT|35.95|14.42
Hafnarfjörður|hafnarfjorður|IS|64.07|-21.94
Blauwgrond||SR|5.84|-55.12
Kuala Belait||BN|4.58|114.23
Bayanhongor||MN|46.19|100.72
Baie-Mahault||GP|16.27|-61.59
Reino de Antula||GW|11.90|-15.58
Seria||BN|4.61|114.32
Ulaangom||MN|49.98|92.07
Oranjestad||AW|12.52|-70.03
Faaa||PF|-17.56|-149.60
Latour||SR|5.80|-55.21
George Town||KY|19.29|-81.37
El Marsa||EH|27.10|-13.42
Le Gosier||GP|16.21|-61.49
Popondetta||PG|-8.77|148.23
Saint Helier||JE|49.19|-2.10
Labasa||FJ|-16.43|179.36
Phuntsholing||BT|26.85|89.39
Soroca||MD|48.16|28.28
Madang||PG|-5.22|145.79
Freeport||BS|26.53|-78.70
Kyrenia||CY|35.34|33.32
Marabella||TT|10.31|-61.45
Gibraltar||GI|36.14|-5.35
Ocho Rios||JM|18.41|-77.10
Rēzekne|rezekne|LV|56.51|27.34
Papeete||PF|-17.53|-149.57
Matoury||GF|4.85|-52.32
Moutsamoudou||KM|-12.17|44.40
Kokopo||PG|-4.34|152.27
Mendi||PG|-6.15|143.66
Douglas||IM|54.15|-4.48
Nggosi||SB|-9.43|159.92
Koper||SI|45.55|13.73
Punaauia||PF|-17.63|-149.60
Majuro||MH|7.09|171.38
Diego Martin||TT|10.72|-61.57
Gros Islet||LC|14.07|-60.95
Petit-Bourg||GP|16.19|-61.59
Ebebiyin||GQ|2.15|11.33
Mont-Dore||NC|-22.26|166.57
Lami||FJ|-18.11|178.41
Tandai||SB|-9.45|159.95
Kingstown||VC|13.16|-61.23
Espargos||CV|16.76|-22.94
Novo Mesto||SI|45.80|15.17
Triolet||MU|-20.06|57.55
Birkirkara||MT|35.90|14.46
Velenje||SI|46.36|15.11
Washington||US|37.13|-113.51
Saint-Laurent-du-Maroni||GF|5.50|-54.03
Calliaqua||VC|13.13|-61.19
Noord||AW|12.57|-70.03
Kourou||GF|5.16|-52.64
Zhuojiacun||MO|22.16|113.56
Le Robert||MQ|14.68|-60.94
Providenciales||TC|21.78|-72.25
Mosta||MT|35.91|14.43
Pontbuiten||SR|5.79|-55.21
Massawa||ER|15.61|39.47
Victoria||SC|-4.62|55.46
Sainte-Anne||GP|16.23|-61.38
Valmiera||LV|57.54|25.43
Rainville||SR|5.83|-55.14
Le Moule||GP|16.33|-61.35
Sliema||MT|35.91|14.50
Nuku‘alofa|nukualofa|TO|-21.14|-175.20
Tsirang||BT|27.02|90.12
Lai Chi Van||MO|22.12|113.55
Maliana||TL|-8.99|125.22
Suai||TL|-9.31|125.26
Tanki Leendert||AW|12.54|-70.02
Punākha|punakha|BT|27.59|89.88
Assab||ER|13.01|42.74
Assomada||CV|15.10|-23.68
San Ignacio||BZ|17.16|-89.07
Goodlands||MU|-20.04|57.65
Bandariba||CW|12.09|-68.83
Kola'a|kolaa|SB|-9.44|159.97
Yigo Village||GU|13.54|144.89
Andorra la Vella||AD|42.51|1.52
Sainte-Marie||MQ|14.78|-60.99
Dalap-Uliga-Dorrit||MH|7.09|171.38
Sainte-Rose||GP|16.33|-61.70
Castries||LC|14.00|-61.01
Charlotte Amalie||VI|18.34|-64.93
Capesterre-Belle-Eau||GP|16.04|-61.56
Reykjanesbær|reykjanesbaer|IS|64.00|-22.56
Tamuning-Tumon-Harmon Village||GU|13.49|144.78
Tamuning||GU|13.49|144.78
Le François|le francois|MQ|14.62|-60.90
Flora||SR|5.80|-55.20
Herceg Novi||ME|42.45|18.54
Tadjoura||DJ|11.79|42.88
Pljevlja||ME|43.36|19.36
Dumbéa|dumbea|NC|-22.16|166.46
Welgelegen||SR|5.84|-55.22
Akureyri||IS|65.68|-18.09
Tutong||BN|4.80|114.65
Rémire-Montjoly|remire-montjoly|GF|4.92|-52.27
Likisá|likisa|TL|-8.59|125.34
Vura||SB|-9.44|159.99
Serasa||BN|5.02|115.06
Lelydorp||SR|5.70|-55.23
Koungou||YT|-12.73|45.20
Bel Air Rivière Sèche|bel air riviere seche|MU|-20.26|57.75
Dudelange||LU|49.48|6.09
Budva||ME|42.29|18.84
Ptuj||SI|46.42|15.87
Mendefera||ER|14.89|38.82
Labattoir||YT|-12.78|45.28
Bar||ME|42.09|19.10
Killarney||BS|25.05|-77.42
Sigatoka||FJ|-18.14|177.51
Arta||DJ|11.53|42.85
San Pedro||BZ|17.92|-87.97
Ducos||MQ|14.58|-60.97
Aileu||TL|-8.73|125.57
Fomboni||KM|-12.29|43.74
Lospalos||TL|-8.52|127.00
Kaouéni|kaoueni|YT|-12.77|45.22
Saint-Joseph||MQ|14.67|-61.04
Liang||BN|4.68|114.50
Qormi||MT|35.88|14.47
Washington||US|40.70|-89.41
Roseau||DM|15.30|-61.39
Saint Peter Port||GG|49.46|-2.54
Atsabe||TL|-8.93|125.40
Maubara||TL|-8.61|125.21
Monte-Carlo||MC|43.74|7.43
Keflavík|keflavik|IS|64.00|-22.56
Barentu||ER|15.11|37.59
Mtsapéré|mtsapere|YT|-12.79|45.22
les Escaldes||AD|42.51|1.53
Żabbar|zabbar|MT|35.88|14.54
Malango||SB|-9.42|160.05
Obock||DJ|11.97|43.29
Bijelo Polje||ME|43.04|19.75
Dzaoudzi||YT|-12.78|45.26
West Bay||KY|19.38|-81.39
Orange Walk||BZ|18.08|-88.56
Santa Cruz||AW|12.51|-69.98
Mangilao Village||GU|13.45|144.80
Cetinje||ME|42.39|18.91
La Trinité|la trinite|MQ|14.74|-60.96
Nuuk||GL|64.18|-51.72
Belmopan||BZ|17.25|-88.76
Avarua||CK|-21.21|-159.78
Tórshavn|torshavn|FO|62.01|-6.77
Basseterre||KN|17.30|-62.72
Pago Pago||AS|-14.28|-170.70
Basse-Terre||GP|16.00|-61.73
Mariehamn||AX|60.10|19.93
Kralendijk||BQ|12.15|-68.27
Road Town||VG|18.43|-64.62
Saint George's|saint georges|GD|12.05|-61.75
Palikir||FM|6.92|158.16
Valletta||MT|35.90|14.51
Funafuti||TV|-8.52|179.19
Saint-Pierre||PM|46.78|-56.18
Gustavia||BL|17.90|-62.85
Marigot||MF|18.07|-63.08
Vaduz||LI|47.14|9.52
Lobamba||SZ|-26.47|31.20
San Marino||SM|43.94|12.45
Cockburn Town||TC|21.46|-71.14
Longyearbyen||SJ|78.22|15.65
Stanley||FK|-51.69|-57.86
The Valley||AI|18.22|-63.06
Ciudad de la Paz||GQ|1.59|10.82
Philipsburg||SX|18.03|-63.05
Mata-Utu||WF|-13.28|-176.17
Yaren||NR|-0.55|166.93
Hagåtña|hagatna|GU|13.48|144.75
Brades||MS|16.79|-62.21
Hamilton||BM|32.29|-64.78
Kingston||NF|-29.05|167.97
Vatican City||VA|41.90|12.45
Jamestown||SH|-15.92|-5.72
Alofi||NU|-19.05|-169.92
Flying Fish Cove||CX|-10.42|105.68
West Island||CC|-12.16|96.82
Adamstown||PN|-25.07|-130.10
Port-aux-Français|port-aux-francais|TF|-49.35|70.22
Grytviken||GS|-54.28|-36.51
Plymouth||MS|16.71|-62.21
Ngerulmud||PW|7.50|134.62
"""

/** In parts, because one constant cannot be longer than 64 KB. */
internal val CITY_ROWS: List<String> = listOf(CITIES_1, CITIES_2)
