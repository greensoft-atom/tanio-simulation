using System.Collections.Generic;
using UnityEngine.Analytics;

public static class CustomEventsManager
{
	public static void Send_RateGameOverButton(bool isMulti)
	{
		Analytics.CustomEvent("Rate_GameOverButton", new Dictionary<string, object> { { "isMulti", isMulti } });
	}

	public static void Send_RatePopUpPanel(string state, bool isMulti)
	{
		Analytics.CustomEvent("Rate_PopUpPanel", new Dictionary<string, object>
		{
			{ "state", state },
			{ "isMulti", isMulti }
		});
	}

	public static void Send_VideoRevive(bool isMulti)
	{
		Analytics.CustomEvent("Video_Revive", new Dictionary<string, object> { { "isMulti", isMulti } });
	}

	public static void Send_VideoConsumables(int amount, bool isMulti)
	{
		Analytics.CustomEvent("Video_Consumables", new Dictionary<string, object>
		{
			{ "amount", amount },
			{ "isMulti", isMulti }
		});
	}

	public static void Send_PopUpVideoRevive(bool accepted, bool isMulti)
	{
		Analytics.CustomEvent("PopUp_VideoRevive", new Dictionary<string, object>
		{
			{ "accepted", accepted },
			{ "isMulti", isMulti }
		});
	}

	public static void Send_PopUpVideoConsumables(bool accepted, bool isMulti)
	{
		Analytics.CustomEvent("PopUp_VideoConsumables", new Dictionary<string, object>
		{
			{ "accepted", accepted },
			{ "isMulti", isMulti }
		});
	}

	public static void Send_PlayOnline()
	{
		Analytics.CustomEvent("Send_PlayOnline");
	}

	public static void Send_PlayOffline()
	{
		Analytics.CustomEvent("Send_PlayOffline");
	}

	public static void Send_ShareGameOverButton(bool isMulti)
	{
		Analytics.CustomEvent("Send_ShareGameOverButton", new Dictionary<string, object> { { "isMulti", isMulti } });
	}

	public static void Test()
	{
		int num = 5;
		int num2 = 100;
		string value = "Weapon_102";
		Analytics.CustomEvent("gameOver", new Dictionary<string, object>
		{
			{ "potions", num },
			{ "coins", num2 },
			{ "activeWeapon", value }
		});
	}
}
