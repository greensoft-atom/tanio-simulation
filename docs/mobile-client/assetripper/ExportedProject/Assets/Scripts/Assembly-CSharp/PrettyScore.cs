public static class PrettyScore
{
	public static string BeautifyScore(float score)
	{
		if (score < 1000f)
		{
			return score.ToString("0") + string.Empty;
		}
		if (score < 1000000f)
		{
			return (score / 1000f).ToString("0.0") + "k";
		}
		return (score / 1000000f).ToString("0.0") + "m";
	}
}
