/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2025 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 */

package com.shatteredpixel.shatteredpixeldungeon.messages;

import java.util.Locale;

public enum Languages {
	KOREAN("한국어",      	"ko", 	Status.O_COMPLETE),
	ENGLISH("english",      "",   	Status.X_UNFINISH),
	RUSSIAN("русский",      "ru", 	Status.X_UNFINISH),
	CHI_SMPL("简体中文",     "zh", 	Status.X_UNFINISH),
	SPANISH("español",      "es", 	Status.X_UNFINISH),
	PORTUGUESE("português", "pt", 	Status.X_UNFINISH),
	GERMAN("deutsch",       "de", 	Status.X_UNFINISH),
	FRENCH("français",      "fr", 	Status.X_UNFINISH),
	JAPANESE("日本語",       "ja", 	Status.X_UNFINISH),
	CHI_TRAD("繁體中文","zh-hant", 	Status.X_UNFINISH),
	POLISH("polski",        "pl", 	Status.X_UNFINISH),
	VIETNAMESE("tiếng việt","vi", 	Status.X_UNFINISH),
	TURKISH("türkçe",       "tr", 	Status.X_UNFINISH),
	INDONESIAN("indonésien","in", 	Status.X_UNFINISH),
	ITALIAN("italiano",	  "it", 	Status.X_UNFINISH),
	UKRANIAN("українська",  "uk", 	Status.X_UNFINISH),
	CZECH("čeština",        "cs", 	Status.X_UNFINISH),
	HUNGARIAN("magyar",     "hu", 	Status.X_UNFINISH),
	DUTCH("nederlands",     "nl", 	Status.X_UNFINISH),
	GREEK("ελληνικά",       "el", 	Status.X_UNFINISH),
	BELARUSIAN("беларуская","be", 	Status.X_UNFINISH),
	ESPERANTO("esperanto",  "eo", 	Status.X_UNFINISH);

	public enum Status{
		//below 80% translated languages are not added or removed
		X_UNFINISH, //unfinished, ~80-99% translated
		__UNREVIEW, //unreviewed, but 100% translated
		O_COMPLETE, //complete, 100% reviewed
	}

	private String name;
	private String code;
	private Status status;

	Languages(String name, String code, Status status){
		this.name = name;
		this.code = code;
		this.status = status;
	}

	public String nativeName(){
		return name;
	}

	public String code(){
		return code;
	}

	public Status status(){
		return status;
	}

	public static Languages matchLocale(Locale locale){
		//special case for chinese traditional, which matches more specifically than other languages
		if (locale.getLanguage().equals("zh") && locale.toString().contains("Hant")){
			return Languages.CHI_TRAD;
		}
		return matchCode(locale.getLanguage());
	}

	public static Languages matchCode(String code){
		for (Languages lang : Languages.values()){
			if (lang.code().equals(code))
				return lang;
		}
		return ENGLISH;
	}

}
