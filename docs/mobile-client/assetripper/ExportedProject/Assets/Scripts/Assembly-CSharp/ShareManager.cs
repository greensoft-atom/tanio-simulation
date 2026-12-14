using UnityEngine;
using VoxelBusters.NativePlugins;

public class ShareManager : MonoBehaviour
{
	public PackagesManager packagesManager;

	private int currentScore;

	private string text = "I just scored SCORE_HERE on War.io Tanks ! That was so cool! Can you beat my score?";

	public void Share(int score)
	{
		currentScore = score;
		ShareSheet shareSheet = new ShareSheet();
		shareSheet.Text = BuildMessage();
		shareSheet.AttachScreenShot();
		NPBinding.UI.SetPopoverPointAtLastTouchPosition();
		NPBinding.Sharing.ShowView(shareSheet, (eShareResult _result) =>
		{
		});
	}

	private string BuildMessage()
	{
		string text = this.text.Replace("SCORE_HERE", currentScore + string.Empty);
		return text + packagesManager.GetShareURL();
	}
}
