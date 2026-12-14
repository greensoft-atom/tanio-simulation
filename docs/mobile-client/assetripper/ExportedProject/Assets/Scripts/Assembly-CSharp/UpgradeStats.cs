public class UpgradeStats
{
	public static float[] HealthValues = new float[5] { 0f, 10f, 20f, 35f, 60f };

	public static float[] HealValues = new float[5] { 0f, 0.3f, 0.7f, 1.2f, 2f };

	public static float[] SpeedValues = new float[5] { 0f, 0.3f, 0.7f, 1.2f, 2f };

	public static float[] BodyDamageValues = new float[5] { 0f, 2f, 6f, 10f, 15f };

	public static float[] DamageValues = new float[5] { 0f, 1f, 2.5f, 4f, 6f };

	public static float[] AttackSpeedValues = new float[5] { 0f, 0.1f, 0.2f, 0.3f, 0.4f };

	public static float[] BulletSpeedValues = new float[5] { 0f, 0.5f, 1.2f, 2f, 3f };

	public static float[] BulletPenetrationValues = new float[5] { 0f, 0.1f, 0.3f, 0.5f, 0.75f };

	public static int[] prices = new int[5] { 0, 100, 225, 400, 600 };

	public static float ReturnHealthValue(int index)
	{
		return HealthValues[index];
	}

	public static float ReturnHealValue(int index)
	{
		return HealValues[index];
	}

	public static float ReturnSpeedValue(int index)
	{
		return SpeedValues[index];
	}

	public static float ReturnBodyDamageValue(int index)
	{
		return BodyDamageValues[index];
	}

	public static float ReturnDamageValue(int index)
	{
		return DamageValues[index];
	}

	public static float ReturnAttackSpeedValue(int index)
	{
		return AttackSpeedValues[index];
	}

	public static float ReturnBulletSpeedValue(int index)
	{
		return BulletSpeedValues[index];
	}

	public static float ReturnBulletPenetrationValue(int index)
	{
		return BulletPenetrationValues[index];
	}
}
