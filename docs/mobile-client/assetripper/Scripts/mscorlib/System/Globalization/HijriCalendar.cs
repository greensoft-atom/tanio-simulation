using System.IO;
using System.Runtime.InteropServices;

namespace System.Globalization;

/// <summary>Represents the Hijri calendar.</summary>
[Serializable]
[ComVisible(true)]
[MonoTODO("Serialization format not compatible with .NET")]
public class HijriCalendar : Calendar
{
	/// <summary>Represents the current era. This field is constant.</summary>
	public static readonly int HijriEra = 1;

	internal static readonly int M_MinFixed = CCHijriCalendar.fixed_from_dmy(1, 1, 1);

	internal static readonly int M_MaxFixed = CCGregorianCalendar.fixed_from_dmy(31, 12, 9999);

	internal int M_AddHijriDate;

	private static DateTime Min = new DateTime(622, 7, 18, 0, 0, 0);

	private static DateTime Max = new DateTime(9999, 12, 31, 11, 59, 59);

	/// <summary>Gets the list of eras in the <see cref="T:System.Globalization.HijriCalendar" />.</summary>
	/// <returns>An array of integers that represents the eras in the <see cref="T:System.Globalization.HijriCalendar" />.</returns>
	public override int[] Eras => new int[1] { HijriEra };

	/// <summary>Gets or sets the number of days to add or subtract from the calendar to accommodate the variances in the start and the end of Ramadan and to accommodate the date difference between countries/regions.</summary>
	/// <returns>An integer from -2 to 2 that represents the number of days to add or subtract from the calendar.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The property is being set to an invalid value. </exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.RegistryPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	/// </PermissionSet>
	[MonoTODO("Not supported")]
	public int HijriAdjustment
	{
		get
		{
			throw new NotImplementedException();
		}
		set
		{
			throw new NotImplementedException();
		}
	}

	/// <summary>Gets or sets the last year of a 100-year range that can be represented by a 2-digit year.</summary>
	/// <returns>The last year of a 100-year range that can be represented by a 2-digit year.</returns>
	/// <exception cref="T:System.InvalidOperationException">This calendar is read-only.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The value in a set operation is less than 100 or greater than 9666.</exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.RegistryPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	/// </PermissionSet>
	public override int TwoDigitYearMax
	{
		get
		{
			return twoDigitYearMax;
		}
		set
		{
			CheckReadOnly();
			M_ArgumentInRange("value", value, 100, M_MaxYear);
			twoDigitYearMax = value;
		}
	}

	internal virtual int AddHijriDate
	{
		get
		{
			return M_AddHijriDate;
		}
		set
		{
			CheckReadOnly();
			if (value < -3 && value > 3)
			{
				throw new ArgumentOutOfRangeException("AddHijriDate", "Value should be between -3 and 3.");
			}
			M_AddHijriDate = value;
		}
	}

	/// <summary>Gets the earliest date and time supported by this calendar.</summary>
	/// <returns>The earliest date and time supported by the <see cref="T:System.Globalization.HijriCalendar" /> type, which is equivalent to the first moment of July 18, 622 C.E. in the Gregorian calendar.</returns>
	[ComVisible(false)]
	public override DateTime MinSupportedDateTime => Min;

	/// <summary>Gets the latest date and time supported by this calendar.</summary>
	/// <returns>The latest date and time supported by the <see cref="T:System.Globalization.HijriCalendar" /> type, which is equivalent to the last moment of December 31, 9999 C.E. in the Gregorian calendar.</returns>
	[ComVisible(false)]
	public override DateTime MaxSupportedDateTime => Max;

	/// <summary>Initializes a new instance of the <see cref="T:System.Globalization.HijriCalendar" /> class.</summary>
	public HijriCalendar()
	{
		M_AbbrEraNames = new string[1] { "A.H." };
		M_EraNames = new string[1] { "Anno Hegirae" };
		if (twoDigitYearMax == 99)
		{
			twoDigitYearMax = 1451;
		}
	}

	internal void M_CheckFixedHijri(string param, int rdHijri)
	{
		if (rdHijri < M_MinFixed || rdHijri > M_MaxFixed - AddHijriDate)
		{
			StringWriter stringWriter = new StringWriter();
			CCHijriCalendar.dmy_from_fixed(out var day, out var month, out var year, M_MaxFixed - AddHijriDate);
			if (AddHijriDate != 0)
			{
				stringWriter.Write("This HijriCalendar (AddHijriDate {0}) allows dates from 1. 1. 1 to {1}. {2}. {3}.", AddHijriDate, day, month, year);
			}
			else
			{
				stringWriter.Write("HijriCalendar allows dates from 1.1.1 to {0}.{1}.{2}.", day, month, year);
			}
			throw new ArgumentOutOfRangeException(param, stringWriter.ToString());
		}
	}

	internal void M_CheckDateTime(DateTime time)
	{
		int rdHijri = CCFixed.FromDateTime(time) - AddHijriDate;
		M_CheckFixedHijri("time", rdHijri);
	}

	internal int M_FromDateTime(DateTime time)
	{
		return CCFixed.FromDateTime(time) - AddHijriDate;
	}

	internal DateTime M_ToDateTime(int rd)
	{
		return CCFixed.ToDateTime(rd + AddHijriDate);
	}

	internal DateTime M_ToDateTime(int date, int hour, int minute, int second, int milliseconds)
	{
		return CCFixed.ToDateTime(date + AddHijriDate, hour, minute, second, milliseconds);
	}

	internal void M_CheckEra(ref int era)
	{
		if (era == 0)
		{
			era = HijriEra;
		}
		if (era != HijriEra)
		{
			throw new ArgumentException("Era value was not valid.");
		}
	}

	internal override void M_CheckYE(int year, ref int era)
	{
		M_CheckEra(ref era);
		M_ArgumentInRange("year", year, 1, 9666);
	}

	internal void M_CheckYME(int year, int month, ref int era)
	{
		M_CheckYE(year, ref era);
		if (month < 1 || month > 12)
		{
			throw new ArgumentOutOfRangeException("month", "Month must be between one and twelve.");
		}
		if (year == 9666)
		{
			int rdHijri = CCHijriCalendar.fixed_from_dmy(1, month, year);
			M_CheckFixedHijri("month", rdHijri);
		}
	}

	internal void M_CheckYMDE(int year, int month, int day, ref int era)
	{
		M_CheckYME(year, month, ref era);
		M_ArgumentInRange("day", day, 1, GetDaysInMonth(year, month, HijriEra));
		if (year == 9666)
		{
			int rdHijri = CCHijriCalendar.fixed_from_dmy(day, month, year);
			M_CheckFixedHijri("day", rdHijri);
		}
	}

	/// <summary>Returns a <see cref="T:System.DateTime" /> that is the specified number of months away from the specified <see cref="T:System.DateTime" />.</summary>
	/// <returns>The <see cref="T:System.DateTime" /> that results from adding the specified number of months to the specified <see cref="T:System.DateTime" />.</returns>
	/// <param name="time">The <see cref="T:System.DateTime" /> to add months to. </param>
	/// <param name="months">The number of months to add. </param>
	/// <exception cref="T:System.ArgumentException">The resulting <see cref="T:System.DateTime" />.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="months" /> is less than -120000.-or- <paramref name="months" /> is greater than 120000. </exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.RegistryPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Read="\" />
	/// </PermissionSet>
	public override DateTime AddMonths(DateTime time, int months)
	{
		int date = M_FromDateTime(time);
		CCHijriCalendar.dmy_from_fixed(out var day, out var month, out var year, date);
		month += months;
		year += CCMath.div_mod(out month, month, 12);
		date = CCHijriCalendar.fixed_from_dmy(day, month, year);
		M_CheckFixedHijri("time", date);
		return M_ToDateTime(date).Add(time.TimeOfDay);
	}

	/// <summary>Returns a <see cref="T:System.DateTime" /> that is the specified number of years away from the specified <see cref="T:System.DateTime" />.</summary>
	/// <returns>The <see cref="T:System.DateTime" /> that results from adding the specified number of years to the specified <see cref="T:System.DateTime" />.</returns>
	/// <param name="time">The <see cref="T:System.DateTime" /> to add years to. </param>
	/// <param name="years">The number of years to add. </param>
	/// <exception cref="T:System.ArgumentException">The resulting <see cref="T:System.DateTime" /> is outside the supported range. </exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.RegistryPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Read="\" />
	/// </PermissionSet>
	public override DateTime AddYears(DateTime time, int years)
	{
		int date = M_FromDateTime(time);
		CCHijriCalendar.dmy_from_fixed(out var day, out var month, out var year, date);
		year += years;
		date = CCHijriCalendar.fixed_from_dmy(day, month, year);
		M_CheckFixedHijri("time", date);
		return M_ToDateTime(date).Add(time.TimeOfDay);
	}

	/// <summary>Returns the day of the month in the specified <see cref="T:System.DateTime" />.</summary>
	/// <returns>An integer from 1 to 30 that represents the day of the month in the specified <see cref="T:System.DateTime" />.</returns>
	/// <param name="time">The <see cref="T:System.DateTime" /> to read. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.RegistryPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Read="\" />
	/// </PermissionSet>
	public override int GetDayOfMonth(DateTime time)
	{
		int num = M_FromDateTime(time);
		M_CheckFixedHijri("time", num);
		return CCHijriCalendar.day_from_fixed(num);
	}

	/// <summary>Returns the day of the week in the specified <see cref="T:System.DateTime" />.</summary>
	/// <returns>A <see cref="T:System.DayOfWeek" /> value that represents the day of the week in the specified <see cref="T:System.DateTime" />.</returns>
	/// <param name="time">The <see cref="T:System.DateTime" /> to read. </param>
	public override DayOfWeek GetDayOfWeek(DateTime time)
	{
		int num = M_FromDateTime(time);
		M_CheckFixedHijri("time", num);
		return CCFixed.day_of_week(num);
	}

	/// <summary>Returns the day of the year in the specified <see cref="T:System.DateTime" />.</summary>
	/// <returns>An integer from 1 to 355 that represents the day of the year in the specified <see cref="T:System.DateTime" />.</returns>
	/// <param name="time">The <see cref="T:System.DateTime" /> to read. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.RegistryPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Read="\" />
	/// </PermissionSet>
	public override int GetDayOfYear(DateTime time)
	{
		int num = M_FromDateTime(time);
		M_CheckFixedHijri("time", num);
		int year = CCHijriCalendar.year_from_fixed(num);
		int num2 = CCHijriCalendar.fixed_from_dmy(1, 1, year);
		return num - num2 + 1;
	}

	/// <summary>Returns the number of days in the specified month of the specified year and era.</summary>
	/// <returns>The number of days in the specified month in the specified year in the specified era.</returns>
	/// <param name="year">An integer that represents the year. </param>
	/// <param name="month">An integer from 1 to 12 that represents the month. </param>
	/// <param name="era">An integer that represents the era. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="era" /> is outside the range supported by this calendar. -or- <paramref name="year" /> is outside the range supported by this calendar.-or- <paramref name="month" /> is outside the range supported by this calendar. </exception>
	public override int GetDaysInMonth(int year, int month, int era)
	{
		M_CheckYME(year, month, ref era);
		int num = CCHijriCalendar.fixed_from_dmy(1, month, year);
		int num2 = CCHijriCalendar.fixed_from_dmy(1, month + 1, year);
		return num2 - num;
	}

	/// <summary>Returns the number of days in the specified year and era.</summary>
	/// <returns>The number of days in the specified year and era. The number of days is 354 in a common year or 355 in a leap year.</returns>
	/// <param name="year">An integer that represents the year. </param>
	/// <param name="era">An integer that represents the era. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="year" /> or <paramref name="era" /> is outside the range supported by this calendar. </exception>
	public override int GetDaysInYear(int year, int era)
	{
		M_CheckYE(year, ref era);
		int num = CCHijriCalendar.fixed_from_dmy(1, 1, year);
		int num2 = CCHijriCalendar.fixed_from_dmy(1, 1, year + 1);
		return num2 - num;
	}

	/// <summary>Returns the era in the specified <see cref="T:System.DateTime" />.</summary>
	/// <returns>An integer that represents the era in the specified <see cref="T:System.DateTime" />.</returns>
	/// <param name="time">The <see cref="T:System.DateTime" /> to read. </param>
	public override int GetEra(DateTime time)
	{
		M_CheckDateTime(time);
		return HijriEra;
	}

	/// <summary>Calculates the leap month for a specified year and era.</summary>
	/// <returns>Always 0 because the <see cref="T:System.Globalization.HijriCalendar" /> type does not support the notion of a leap month.</returns>
	/// <param name="year">A year.</param>
	/// <param name="era">An era. Specify <see cref="F:System.Globalization.Calendar.CurrentEra" /> or <see cref="F:System.Globalization.HijriCalendar.HijriEra" />.</param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="year" /> is less than the Hijri calendar year 1 or greater than the year 9666.-or-<paramref name="era" /> is not <see cref="F:System.Globalization.Calendar.CurrentEra" /> or <see cref="F:System.Globalization.HijriCalendar.HijriEra" />.</exception>
	[ComVisible(false)]
	public override int GetLeapMonth(int year, int era)
	{
		return 0;
	}

	/// <summary>Returns the month in the specified <see cref="T:System.DateTime" />.</summary>
	/// <returns>An integer from 1 to 12 that represents the month in the specified <see cref="T:System.DateTime" />.</returns>
	/// <param name="time">The <see cref="T:System.DateTime" /> to read. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.RegistryPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Read="\" />
	/// </PermissionSet>
	public override int GetMonth(DateTime time)
	{
		int num = M_FromDateTime(time);
		M_CheckFixedHijri("time", num);
		return CCHijriCalendar.month_from_fixed(num);
	}

	/// <summary>Returns the number of months in the specified year and era.</summary>
	/// <returns>The number of months in the specified year and era.</returns>
	/// <param name="year">An integer that represents the year. </param>
	/// <param name="era">An integer that represents the era. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="era" /> is outside the range supported by this calendar. -or- <paramref name="year" /> is outside the range supported by this calendar. </exception>
	public override int GetMonthsInYear(int year, int era)
	{
		M_CheckYE(year, ref era);
		return 12;
	}

	/// <summary>Returns the year in the specified <see cref="T:System.DateTime" />.</summary>
	/// <returns>An integer that represents the year in the specified <see cref="T:System.DateTime" />.</returns>
	/// <param name="time">The <see cref="T:System.DateTime" /> to read. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.RegistryPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Read="\" />
	/// </PermissionSet>
	public override int GetYear(DateTime time)
	{
		int num = M_FromDateTime(time);
		M_CheckFixedHijri("time", num);
		return CCHijriCalendar.year_from_fixed(num);
	}

	/// <summary>Determines whether the specified date is a leap day.</summary>
	/// <returns>true if the specified day is a leap day; otherwise, false.</returns>
	/// <param name="year">An integer that represents the year. </param>
	/// <param name="month">An integer from 1 to 12 that represents the month. </param>
	/// <param name="day">An integer from 1 to 30 that represents the day. </param>
	/// <param name="era">An integer that represents the era. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="era" /> is outside the range supported by this calendar. -or- <paramref name="year" /> is outside the range supported by this calendar.-or- <paramref name="month" /> is outside the range supported by this calendar.-or- <paramref name="day" /> is outside the range supported by this calendar. </exception>
	public override bool IsLeapDay(int year, int month, int day, int era)
	{
		M_CheckYMDE(year, month, day, ref era);
		return IsLeapYear(year) && month == 12 && day == 30;
	}

	/// <summary>Determines whether the specified month in the specified year and era is a leap month.</summary>
	/// <returns>This method always returns false.</returns>
	/// <param name="year">An integer that represents the year. </param>
	/// <param name="month">An integer from 1 to 12 that represents the month. </param>
	/// <param name="era">An integer that represents the era. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="era" /> is outside the range supported by this calendar. -or- <paramref name="year" /> is outside the range supported by this calendar.-or- <paramref name="month" /> is outside the range supported by this calendar. </exception>
	public override bool IsLeapMonth(int year, int month, int era)
	{
		M_CheckYME(year, month, ref era);
		return false;
	}

	/// <summary>Determines whether the specified year in the specified era is a leap year.</summary>
	/// <returns>true if the specified year is a leap year; otherwise, false.</returns>
	/// <param name="year">An integer that represents the year. </param>
	/// <param name="era">An integer that represents the era. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="era" /> is outside the range supported by this calendar. -or- <paramref name="year" /> is outside the range supported by this calendar. </exception>
	public override bool IsLeapYear(int year, int era)
	{
		M_CheckYE(year, ref era);
		return CCHijriCalendar.is_leap_year(year);
	}

	/// <summary>Returns a <see cref="T:System.DateTime" /> that is set to the specified date, time, and era.</summary>
	/// <returns>The <see cref="T:System.DateTime" /> that is set to the specified date and time in the current era.</returns>
	/// <param name="year">An integer that represents the year. </param>
	/// <param name="month">An integer from 1 to 12 that represents the month. </param>
	/// <param name="day">An integer from 1 to 30 that represents the day. </param>
	/// <param name="hour">An integer from 0 to 23 that represents the hour. </param>
	/// <param name="minute">An integer from 0 to 59 that represents the minute. </param>
	/// <param name="second">An integer from 0 to 59 that represents the second. </param>
	/// <param name="millisecond">An integer from 0 to 999 that represents the millisecond. </param>
	/// <param name="era">An integer that represents the era. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="era" /> is outside the range supported by this calendar. -or- <paramref name="year" /> is outside the range supported by this calendar.-or- <paramref name="month" /> is outside the range supported by this calendar.-or- <paramref name="day" /> is outside the range supported by this calendar.-or- <paramref name="hour" /> is less than zero or greater than 23.-or- <paramref name="minute" /> is less than zero or greater than 59.-or- <paramref name="second" /> is less than zero or greater than 59.-or- <paramref name="millisecond" /> is less than zero or greater than 999. </exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.RegistryPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Read="\" />
	/// </PermissionSet>
	public override DateTime ToDateTime(int year, int month, int day, int hour, int minute, int second, int millisecond, int era)
	{
		M_CheckYMDE(year, month, day, ref era);
		M_CheckHMSM(hour, minute, second, millisecond);
		int date = CCHijriCalendar.fixed_from_dmy(day, month, year);
		return M_ToDateTime(date, hour, minute, second, millisecond);
	}

	/// <summary>Converts the specified year to a four-digit year by using the <see cref="P:System.Globalization.HijriCalendar.TwoDigitYearMax" /> property to determine the appropriate century.</summary>
	/// <returns>An integer that contains the four-digit representation of <paramref name="year" />.</returns>
	/// <param name="year">A two-digit or four-digit integer that represents the year to convert. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="year" /> is outside the range supported by this calendar. </exception>
	public override int ToFourDigitYear(int year)
	{
		return base.ToFourDigitYear(year);
	}
}
